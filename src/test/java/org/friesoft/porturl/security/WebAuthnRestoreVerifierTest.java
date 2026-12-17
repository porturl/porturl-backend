package org.friesoft.porturl.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WebAuthnRestoreVerifierTest {

    private static final String RP_ID = "portal.example.com";
    private static final String ORIGIN = "android:apk-key-hash:abcDEF1234567890_xyz";
    private static final String CHALLENGE = "dGVzdC1jaGFsbGVuZ2UtMzItYnl0ZXM";
    private static final String USER_HANDLE = "dXNlci1oYW5kbGUtMzItYnl0ZXM";

    private JsonMapper jsonMapper;
    private WebAuthnRestoreVerifier verifier;
    private KeyPair ecKeyPair;
    private byte[] credentialIdBytes;
    private String credentialIdB64;

    @BeforeEach
    void setUp() throws Exception {
        jsonMapper = new JsonMapper();
        verifier = new WebAuthnRestoreVerifier(jsonMapper);

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        ecKeyPair = kpg.generateKeyPair();

        credentialIdBytes = "test-restore-cred-id-01".getBytes(StandardCharsets.UTF_8);
        credentialIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credentialIdBytes);
    }

    @Test
    void verifyRegistration_andAuthentication_succeedsWithSilentUvFalse() throws Exception {
        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L);

        WebAuthnRestoreVerifier.VerifiedRegistration reg = verifier.verifyRegistration(
                regJson, CHALLENGE, RP_ID, List.of(ORIGIN));

        assertEquals(credentialIdB64, reg.credentialId());
        assertEquals(WebAuthnRestoreVerifier.COSE_ALG_ES256, reg.publicKeyAlg());
        assertEquals(ORIGIN, reg.origin());
        assertEquals(0L, reg.signCount());

        String authChallenge = "YXV0aC1jaGFsbGVuZ2UtMzItYnl0ZXM";
        String authJson = buildAuthenticationResponseJson(authChallenge, ORIGIN, RP_ID, 0x01, 0L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");

        WebAuthnRestoreVerifier.ParsedAssertionHeader header = verifier.parseAssertionHeader(authJson);
        assertEquals(credentialIdB64, header.credentialId());
        assertEquals(authChallenge, header.challenge());
        assertEquals(ORIGIN, header.origin());
        assertEquals(USER_HANDLE, header.userHandle());

        WebAuthnRestoreVerifier.VerifiedAuthentication auth = verifier.verifyAuthentication(
                authJson,
                expectation(authChallenge, RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), reg.signCount(), List.of(ORIGIN))
        );
        assertEquals(credentialIdB64, auth.credentialId());
        assertEquals(0L, auth.newSignCount());
    }

    @Test
    void verifyRegistration_andAuthentication_supportsRs256Keys() throws Exception {
        KeyPairGenerator rsaGen = KeyPairGenerator.getInstance("RSA");
        rsaGen.initialize(2048);
        KeyPair rsaKeyPair = rsaGen.generateKeyPair();

        byte[] coseRsaKey = encodeCoseRsaPublicKey((RSAPublicKey) rsaKeyPair.getPublic());
        String regJson = buildRegistrationWithCustomCoseKey(CHALLENGE, ORIGIN, RP_ID, 0x41, 1L, credentialIdBytes, coseRsaKey);

        WebAuthnRestoreVerifier.VerifiedRegistration reg = verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of());
        assertEquals(WebAuthnRestoreVerifier.COSE_ALG_RS256, reg.publicKeyAlg());

        String authJson = buildAuthenticationResponseJson("rsa-chal", ORIGIN, RP_ID, 0x01, 2L, null, rsaKeyPair, "SHA256withRSA");
        WebAuthnRestoreVerifier.VerifiedAuthentication auth = verifier.verifyAuthentication(
                authJson,
                expectation("rsa-chal", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 1L, null)
        );
        assertEquals(2L, auth.newSignCount());
    }

    @Test
    void verifyRegistration_rejectsInvalidTypeFlagsLengthAndMismatches() throws Exception {
        // Wrong clientDataJSON type
        String wrongTypeJson = buildRawRegistration(
                Map.of("type", "webauthn.get", "challenge", CHALLENGE, "origin", ORIGIN),
                encodeAttestationObject(buildAuthData(RP_ID, 0x41, 0L, credentialIdBytes, encodeCoseEc2PublicKey((ECPublicKey) ecKeyPair.getPublic())))
        );
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(wrongTypeJson, CHALLENGE, RP_ID, List.of()));

        // Short authData (< 55 bytes)
        String shortAuthDataJson = buildRawRegistration(
                Map.of("type", "webauthn.create", "challenge", CHALLENGE, "origin", ORIGIN),
                encodeAttestationObject(new byte[40])
        );
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(shortAuthDataJson, CHALLENGE, RP_ID, List.of()));

        // Missing UP flag (0x40 without 0x01)
        String noUpJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x40, 0L);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(noUpJson, CHALLENGE, RP_ID, List.of()));

        // Missing AT flag (0x01 without 0x40)
        String noAtJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x01, 0L);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(noAtJson, CHALLENGE, RP_ID, List.of()));

        // Invalid credentialIdLen = 0
        byte[] zeroCredLenAuthData = buildAuthData(RP_ID, 0x41, 0L, new byte[0], encodeCoseEc2PublicKey((ECPublicKey) ecKeyPair.getPublic()));
        String zeroCredLenJson = buildRawRegistration(
                Map.of("type", "webauthn.create", "challenge", CHALLENGE, "origin", ORIGIN),
                encodeAttestationObject(zeroCredLenAuthData)
        );
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(zeroCredLenJson, CHALLENGE, RP_ID, List.of()));

        // Credential ID mismatch between response.id and authData
        String mismatchCredJson = buildRegistrationWithCustomCoseKey(
                CHALLENGE, ORIGIN, RP_ID, 0x41, 0L,
                "other-cred-id".getBytes(StandardCharsets.UTF_8),
                encodeCoseEc2PublicKey((ECPublicKey) ecKeyPair.getPublic())
        );
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(mismatchCredJson, CHALLENGE, RP_ID, List.of()));

        // Unsupported EC curve (crv = 2)
        ByteArrayOutputStream badCrv = new ByteArrayOutputStream();
        writeCborHeader(badCrv, 5, 3);
        writeCborInt(badCrv, 1);
        writeCborInt(badCrv, 2);
        writeCborInt(badCrv, 3);
        writeCborInt(badCrv, -7);
        writeCborInt(badCrv, -1);
        writeCborInt(badCrv, 2);
        String badCrvJson = buildRegistrationWithCustomCoseKey(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L, credentialIdBytes, badCrv.toByteArray());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(badCrvJson, CHALLENGE, RP_ID, List.of()));

        // Unsupported COSE key type/alg (kty = 1, alg = -8)
        ByteArrayOutputStream badAlg = new ByteArrayOutputStream();
        writeCborHeader(badAlg, 5, 2);
        writeCborInt(badAlg, 1);
        writeCborInt(badAlg, 1);
        writeCborInt(badAlg, 3);
        writeCborInt(badAlg, -8);
        String badAlgJson = buildRegistrationWithCustomCoseKey(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L, credentialIdBytes, badAlg.toByteArray());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(badAlgJson, CHALLENGE, RP_ID, List.of()));
    }

    @Test
    void verifyRegistration_rejectsWrongOriginChallengeOrRpId() throws Exception {
        String webOriginReg = buildRegistrationResponseJson(CHALLENGE, "https://portal.example.com", RP_ID, 0x41, 0L);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(webOriginReg, CHALLENGE, RP_ID, List.of()));

        String emptyHashOriginReg = buildRegistrationResponseJson(CHALLENGE, "android:apk-key-hash:", RP_ID, 0x41, 0L);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(emptyHashOriginReg, CHALLENGE, RP_ID, List.of()));

        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of("android:apk-key-hash:other")));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(regJson, "wrong-challenge", RP_ID, List.of()));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(regJson, CHALLENGE, "wrong.example.com", List.of()));
    }

    @Test
    void verifyAuthentication_rejectsInvalidSignatureSignCountFlagsAndBadInputs() throws Exception {
        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 5L);
        WebAuthnRestoreVerifier.VerifiedRegistration reg = verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of());

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair wrongKey = kpg.generateKeyPair();

        // Wrong signing key
        String badSigAuth = buildAuthenticationResponseJson("chal2", ORIGIN, RP_ID, 0x01, 6L, USER_HANDLE, wrongKey, "SHA256withECDSA");
        var badSigExp = expectation("chal2", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), reg.signCount(), List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(badSigAuth, badSigExp));

        // Unsupported alg during verification
        var badAlgExp = expectation("chal2", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), -999, reg.signCount(), List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(badSigAuth, badAlgExp));

        // SignCount did not advance (5 -> 5)
        String staleCountAuth = buildAuthenticationResponseJson("chal3", ORIGIN, RP_ID, 0x01, 5L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");
        var staleExp = expectation("chal3", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), reg.signCount(), List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(staleCountAuth, staleExp));

        // Missing UP flag (0x00)
        String noUpAuth = buildAuthenticationResponseJson("chal4", ORIGIN, RP_ID, 0x00, 6L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");
        var noUpExp = expectation("chal4", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 5L, List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(noUpAuth, noUpExp));

        // Challenge mismatch
        String wrongChalAuth = buildAuthenticationResponseJson("other", ORIGIN, RP_ID, 0x01, 6L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");
        var chalExp = expectation("expected", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 5L, List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(wrongChalAuth, chalExp));

        // Short authenticatorData (< 37 bytes)
        byte[] clientDataBytes = jsonMapper.writeValueAsBytes(Map.of("type", "webauthn.get", "challenge", "short", "origin", ORIGIN));
        String shortAuthDataJson = jsonMapper.writeValueAsString(Map.of(
                "id", credentialIdB64,
                "response", Map.of(
                        "clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(clientDataBytes),
                        "authenticatorData", WebAuthnRestoreVerifier.encodeBase64Url(new byte[20]),
                        "signature", WebAuthnRestoreVerifier.encodeBase64Url(new byte[16])
                )
        ));
        var shortExp = expectation("short", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 0L, List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(shortAuthDataJson, shortExp));

        // Wrong type in parseAssertionHeader and verifyAuthentication
        byte[] wrongTypeBytes = jsonMapper.writeValueAsBytes(Map.of("type", "webauthn.create", "challenge", "c", "origin", ORIGIN));
        String wrongTypeAuthJson = jsonMapper.writeValueAsString(Map.of(
                "id", credentialIdB64,
                "response", Map.of(
                        "clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(wrongTypeBytes),
                        "authenticatorData", WebAuthnRestoreVerifier.encodeBase64Url(new byte[37]),
                        "signature", WebAuthnRestoreVerifier.encodeBase64Url(new byte[16])
                )
        ));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.parseAssertionHeader(wrongTypeAuthJson));
        var wrongTypeExp = expectation("c", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 0L, List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(wrongTypeAuthJson, wrongTypeExp));

        // Advancing signCount (5 -> 6) -> succeeds
        String okAuth = buildAuthenticationResponseJson("chalOk", ORIGIN, RP_ID, 0x01, 6L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");
        var okExp = expectation("chalOk", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 5L, List.of());
        assertEquals(6L, verifier.verifyAuthentication(okAuth, okExp).newSignCount());
    }

    @Test
    void verifyAuthentication_rejectsOriginOrUserHandleMismatch() throws Exception {
        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L);
        WebAuthnRestoreVerifier.VerifiedRegistration reg = verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of());

        String differentOriginAuth = buildAuthenticationResponseJson(
                "chal5", "android:apk-key-hash:differentHash", RP_ID, 0x01, 0L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");
        var originExp = expectation("chal5", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 0L, List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(differentOriginAuth, originExp));

        String wrongUserHandleAuth = buildAuthenticationResponseJson(
                "chal6", ORIGIN, RP_ID, 0x01, 0L, "other-handle", ecKeyPair, "SHA256withECDSA");
        var handleExp = expectation("chal6", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 0L, List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.verifyAuthentication(wrongUserHandleAuth, handleExp));
    }

    @Test
    void jsonAndBase64AndCborEdgeCases() {
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.parseAssertionHeader(" "));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.parseAssertionHeader("{not-json"));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.parseAssertionHeader("{\"id\":\"abc\"}"));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.parseAssertionHeader("{\"id\":\"\",\"response\":{}}"));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> WebAuthnRestoreVerifier.decodeBase64Url("%%%invalid%%%", "field"));

        // CBOR map with array, semantic tag (major 6), simple values (false, true, null, other), indefinite array & indefinite map, 4-byte & 8-byte ints
        ByteArrayOutputStream cbor = new ByteArrayOutputStream();
        cbor.write((5 << 5) | 31); // indefinite map
        writeCborText(cbor, "arr");
        writeCborHeader(cbor, 4, 2); // definite array [true, false]
        cbor.write((7 << 5) | 21); // true
        cbor.write((7 << 5) | 20); // false
        writeCborText(cbor, "indefArr");
        cbor.write((4 << 5) | 31); // indefinite array [null, simple(19)]
        cbor.write((7 << 5) | 22); // null
        cbor.write((7 << 5) | 19); // simple(19)
        cbor.write(0xFF); // break
        writeCborText(cbor, "tagged");
        writeCborHeader(cbor, 6, 1); // semantic tag 1 wrapping uint32
        writeCborHeader(cbor, 0, 70_000L); // 4-byte uint32 (additionalInfo 26)
        writeCborText(cbor, "big");
        cbor.write((0 << 5) | 27); // 8-byte uint64 (additionalInfo 27)
        cbor.writeBytes(ByteBuffer.allocate(8).putLong(5_000_000_000L).array());
        cbor.write(0xFF); // end indefinite map

        var decoded = verifier.decodeCborMap(cbor.toByteArray(), 0);
        assertNotNull(decoded);

        // Error cases in CBOR decoder
        byte[] notAMap = new byte[]{0x01};
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(notAMap, 0));

        byte[] empty = new byte[0];
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(empty, 0));

        byte[] truncatedUint16 = new byte[]{(byte) ((5 << 5) | 25), 0x00};
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(truncatedUint16, 0));

        byte[] invalidAdditionalInfo = new byte[]{(byte) ((5 << 5) | 28)};
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(invalidAdditionalInfo, 0));

        byte[] unterminatedIndefMap = new byte[]{(byte) ((5 << 5) | 31), 0x01, 0x02};
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(unterminatedIndefMap, 0));

        byte[] unterminatedIndefArr = new byte[]{(byte) ((5 << 5) | 1), 0x01, (byte) ((4 << 5) | 31), 0x01};
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(unterminatedIndefArr, 0));

        byte[] unsupportedIndefBytes = new byte[]{(byte) ((5 << 5) | 1), 0x01, (byte) ((2 << 5) | 31)};
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(unsupportedIndefBytes, 0));

        // Excessive nesting depth (> 16)
        ByteArrayOutputStream deep = new ByteArrayOutputStream();
        for (int i = 0; i < 18; i++) {
            deep.write((5 << 5) | 1);
            deep.write(0x00);
        }
        deep.write(0x00);
        byte[] deepBytes = deep.toByteArray();
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(deepBytes, 0));

        // Indefinite CBOR array exceeding 1024 entries
        ByteArrayOutputStream bigIndefArr = new ByteArrayOutputStream();
        bigIndefArr.write((5 << 5) | 1);
        writeCborText(bigIndefArr, "a");
        bigIndefArr.write((4 << 5) | 31);
        for (int i = 0; i < 1025; i++) {
            bigIndefArr.write(0x00);
        }
        bigIndefArr.write(0xFF);
        byte[] bigIndefArrBytes = bigIndefArr.toByteArray();
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(bigIndefArrBytes, 0));

        // Indefinite CBOR map exceeding 1024 entries
        ByteArrayOutputStream bigIndefMap = new ByteArrayOutputStream();
        bigIndefMap.write((5 << 5) | 31);
        for (int i = 0; i < 1025; i++) {
            writeCborInt(bigIndefMap, i);
            bigIndefMap.write(0x00);
        }
        bigIndefMap.write(0xFF);
        byte[] bigIndefMapBytes = bigIndefMap.toByteArray();
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(bigIndefMapBytes, 0));

        // Indefinite CBOR map with non-text/non-integer key (byte string key)
        ByteArrayOutputStream badKeyIndefMap = new ByteArrayOutputStream();
        badKeyIndefMap.write((5 << 5) | 31);
        writeCborBytes(badKeyIndefMap, new byte[]{1, 2});
        badKeyIndefMap.write(0x00);
        badKeyIndefMap.write(0xFF);
        byte[] badKeyBytes = badKeyIndefMap.toByteArray();
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class, () -> verifier.decodeCborMap(badKeyBytes, 0));
    }

    @Test
    void verifyRegistration_rejectsOversizedCredentialId_andSignCountResetToZero() throws Exception {
        // Credential ID > 384 bytes exceeds VARCHAR(512) Base64URL budget
        byte[] oversizedCredId = new byte[385];
        for (int i = 0; i < oversizedCredId.length; i++) {
            oversizedCredId[i] = (byte) (i & 0xFF);
        }
        byte[] authData = buildAuthData(RP_ID, 0x41, 0L, oversizedCredId, encodeCoseEc2PublicKey((ECPublicKey) ecKeyPair.getPublic()));
        byte[] clientDataBytes = jsonMapper.writeValueAsBytes(Map.of(
                "type", "webauthn.create",
                "challenge", CHALLENGE,
                "origin", ORIGIN
        ));
        String oversizedCredIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(oversizedCredId);
        String oversizedJson = jsonMapper.writeValueAsString(Map.of(
                "id", oversizedCredIdB64,
                "rawId", oversizedCredIdB64,
                "type", "public-key",
                "response", Map.of(
                        "clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(clientDataBytes),
                        "attestationObject", WebAuthnRestoreVerifier.encodeBase64Url(encodeAttestationObject(authData))
                )
        ));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(oversizedJson, CHALLENGE, RP_ID, List.of()));

        // SignCount reset from non-zero (5) -> 0 must be rejected
        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 5L);
        WebAuthnRestoreVerifier.VerifiedRegistration reg = verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of());
        String resetToZeroAuth = buildAuthenticationResponseJson("chalZero", ORIGIN, RP_ID, 0x01, 0L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");
        var resetExp = expectation("chalZero", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 5L, List.of());
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyAuthentication(resetToZeroAuth, resetExp));

        // Transition 0 -> 1 must succeed
        String zeroToOneAuth = buildAuthenticationResponseJson("chalOne", ORIGIN, RP_ID, 0x01, 1L, USER_HANDLE, ecKeyPair, "SHA256withECDSA");
        var zeroToOneExp = expectation("chalOne", RP_ID, reg.origin(), USER_HANDLE, reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 0L, List.of());
        assertEquals(1L, verifier.verifyAuthentication(zeroToOneAuth, zeroToOneExp).newSignCount());
    }

    // --- Test WebAuthn payload builders ---

    private WebAuthnRestoreVerifier.AuthenticationExpectation expectation(
            String challenge,
            String rpId,
            String origin,
            String userHandle,
            String spki,
            int alg,
            long signCount,
            List<String> allowedOrigins
    ) {
        return new WebAuthnRestoreVerifier.AuthenticationExpectation(
                challenge, rpId, origin, userHandle, spki, alg, signCount, allowedOrigins
        );
    }

    private String buildRegistrationResponseJson(
            String challenge,
            String origin,
            String rpId,
            int flags,
            long signCount
    ) throws Exception {
        return buildRegistrationWithCustomCoseKey(
                challenge, origin, rpId, flags, signCount,
                credentialIdBytes,
                encodeCoseEc2PublicKey((ECPublicKey) ecKeyPair.getPublic())
        );
    }

    private String buildRegistrationWithCustomCoseKey(
            String challenge,
            String origin,
            String rpId,
            int flags,
            long signCount,
            byte[] authDataCredId,
            byte[] coseKey
    ) throws Exception {
        byte[] authData = buildAuthData(rpId, flags, signCount, authDataCredId, coseKey);
        return buildRawRegistration(
                Map.of("type", "webauthn.create", "challenge", challenge, "origin", origin),
                encodeAttestationObject(authData)
        );
    }

    private String buildRawRegistration(Map<String, Object> clientDataMap, byte[] attestationObject) throws Exception {
        byte[] clientDataBytes = jsonMapper.writeValueAsBytes(clientDataMap);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(clientDataBytes));
        response.put("attestationObject", WebAuthnRestoreVerifier.encodeBase64Url(attestationObject));

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("id", credentialIdB64);
        root.put("rawId", credentialIdB64);
        root.put("type", "public-key");
        root.put("response", response);
        return jsonMapper.writeValueAsString(root);
    }

    private byte[] buildAuthData(String rpId, int flags, long signCount, byte[] credId, byte[] coseKey) {
        byte[] rpIdHash = WebAuthnRestoreVerifier.sha256(rpId.getBytes(StandardCharsets.UTF_8));
        ByteBuffer authData = ByteBuffer.allocate(32 + 1 + 4 + 16 + 2 + credId.length + coseKey.length);
        authData.put(rpIdHash);
        authData.put((byte) flags);
        authData.putInt((int) signCount);
        authData.put(new byte[16]);
        authData.putShort((short) credId.length);
        authData.put(credId);
        authData.put(coseKey);
        return authData.array();
    }

    private String buildAuthenticationResponseJson(
            String challenge,
            String origin,
            String rpId,
            int flags,
            long signCount,
            String userHandle,
            KeyPair signingKeyPair,
            String sigAlg
    ) throws Exception {
        byte[] clientDataBytes = jsonMapper.writeValueAsBytes(Map.of(
                "type", "webauthn.get",
                "challenge", challenge,
                "origin", origin
        ));
        byte[] rpIdHash = WebAuthnRestoreVerifier.sha256(rpId.getBytes(StandardCharsets.UTF_8));
        ByteBuffer authData = ByteBuffer.allocate(37);
        authData.put(rpIdHash);
        authData.put((byte) flags);
        authData.putInt((int) signCount);
        byte[] authDataBytes = authData.array();

        byte[] clientDataHash = WebAuthnRestoreVerifier.sha256(clientDataBytes);
        Signature sig = Signature.getInstance(sigAlg);
        sig.initSign(signingKeyPair.getPrivate());
        sig.update(authDataBytes);
        sig.update(clientDataHash);
        byte[] signatureBytes = sig.sign();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(clientDataBytes));
        response.put("authenticatorData", WebAuthnRestoreVerifier.encodeBase64Url(authDataBytes));
        response.put("signature", WebAuthnRestoreVerifier.encodeBase64Url(signatureBytes));
        if (userHandle != null) {
            response.put("userHandle", userHandle);
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("id", credentialIdB64);
        root.put("rawId", credentialIdB64);
        root.put("type", "public-key");
        root.put("response", response);
        return jsonMapper.writeValueAsString(root);
    }

    static byte[] encodeAttestationObject(byte[] authData) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeCborHeader(out, 5, 3);
        writeCborText(out, "fmt");
        writeCborText(out, "none");
        writeCborText(out, "attStmt");
        writeCborHeader(out, 5, 0);
        writeCborText(out, "authData");
        writeCborBytes(out, authData);
        return out.toByteArray();
    }

    static byte[] encodeCoseEc2PublicKey(ECPublicKey key) {
        byte[] x = toFixed32(key.getW().getAffineX().toByteArray());
        byte[] y = toFixed32(key.getW().getAffineY().toByteArray());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeCborHeader(out, 5, 5);
        writeCborInt(out, 1);
        writeCborInt(out, 2);
        writeCborInt(out, 3);
        writeCborInt(out, -7);
        writeCborInt(out, -1);
        writeCborInt(out, 1);
        writeCborInt(out, -2);
        writeCborBytes(out, x);
        writeCborInt(out, -3);
        writeCborBytes(out, y);
        return out.toByteArray();
    }

    static byte[] encodeCoseRsaPublicKey(RSAPublicKey key) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeCborHeader(out, 5, 4);
        writeCborInt(out, 1);
        writeCborInt(out, 3); // kty = RSA
        writeCborInt(out, 3);
        writeCborInt(out, -257); // alg = RS256
        writeCborInt(out, -1);
        writeCborBytes(out, key.getModulus().toByteArray());
        writeCborInt(out, -2);
        writeCborBytes(out, key.getPublicExponent().toByteArray());
        return out.toByteArray();
    }

    private static byte[] toFixed32(byte[] raw) {
        byte[] out = new byte[32];
        if (raw.length >= 32) {
            System.arraycopy(raw, raw.length - 32, out, 0, 32);
        } else {
            System.arraycopy(raw, 0, out, 32 - raw.length, raw.length);
        }
        return out;
    }

    private static void writeCborHeader(ByteArrayOutputStream out, int majorType, long value) {
        int prefix = majorType << 5;
        if (value < 24) {
            out.write(prefix | (int) value);
        } else if (value < 256) {
            out.write(prefix | 24);
            out.write((int) value);
        } else if (value < 65536) {
            out.write(prefix | 25);
            out.write((int) (value >> 8));
            out.write((int) (value & 0xFF));
        } else {
            out.write(prefix | 26);
            out.write((int) ((value >> 24) & 0xFF));
            out.write((int) ((value >> 16) & 0xFF));
            out.write((int) ((value >> 8) & 0xFF));
            out.write((int) (value & 0xFF));
        }
    }

    private static void writeCborInt(ByteArrayOutputStream out, long value) {
        if (value >= 0) {
            writeCborHeader(out, 0, value);
        } else {
            writeCborHeader(out, 1, -1L - value);
        }
    }

    private static void writeCborBytes(ByteArrayOutputStream out, byte[] bytes) {
        writeCborHeader(out, 2, bytes.length);
        out.writeBytes(bytes);
    }

    private static void writeCborText(ByteArrayOutputStream out, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        writeCborHeader(out, 3, bytes.length);
        out.writeBytes(bytes);
    }
}
