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

        // Silent restore assertion: UP=true (0x01), UV=false
        String authChallenge = "YXV0aC1jaGFsbGVuZ2UtMzItYnl0ZXM";
        String authJson = buildAuthenticationResponseJson(authChallenge, ORIGIN, RP_ID, 0x01, 0L, USER_HANDLE, ecKeyPair);

        WebAuthnRestoreVerifier.ParsedAssertionHeader header = verifier.parseAssertionHeader(authJson);
        assertEquals(credentialIdB64, header.credentialId());
        assertEquals(authChallenge, header.challenge());
        assertEquals(ORIGIN, header.origin());
        assertEquals(USER_HANDLE, header.userHandle());

        WebAuthnRestoreVerifier.VerifiedAuthentication auth = verifier.verifyAuthentication(
                authJson,
                authChallenge,
                RP_ID,
                reg.origin(),
                USER_HANDLE,
                reg.publicKeySpkiBase64Url(),
                reg.publicKeyAlg(),
                reg.signCount(),
                List.of(ORIGIN)
        );
        assertEquals(credentialIdB64, auth.credentialId());
        assertEquals(0L, auth.newSignCount());
    }

    @Test
    void verifyRegistration_rejectsWrongOriginOrNonAndroidOrigin() throws Exception {
        String webOriginReg = buildRegistrationResponseJson(CHALLENGE, "https://portal.example.com", RP_ID, 0x41, 0L);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(webOriginReg, CHALLENGE, RP_ID, List.of()));

        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of("android:apk-key-hash:other")));
    }

    @Test
    void verifyRegistration_rejectsWrongChallengeOrRpId() throws Exception {
        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L);

        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(regJson, "wrong-challenge", RP_ID, List.of()));
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyRegistration(regJson, CHALLENGE, "wrong.example.com", List.of()));
    }

    @Test
    void verifyAuthentication_rejectsInvalidSignatureOrSignCountRegression() throws Exception {
        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 5L);
        WebAuthnRestoreVerifier.VerifiedRegistration reg = verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of());

        // Sign with a different keypair -> signature must fail
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair wrongKey = kpg.generateKeyPair();

        String badSigAuth = buildAuthenticationResponseJson("chal2", ORIGIN, RP_ID, 0x01, 6L, USER_HANDLE, wrongKey);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyAuthentication(badSigAuth, "chal2", RP_ID, reg.origin(), USER_HANDLE,
                        reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), reg.signCount(), List.of()));

        // SignCount did not advance (5 -> 5) -> must fail
        String staleCountAuth = buildAuthenticationResponseJson("chal3", ORIGIN, RP_ID, 0x01, 5L, USER_HANDLE, ecKeyPair);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyAuthentication(staleCountAuth, "chal3", RP_ID, reg.origin(), USER_HANDLE,
                        reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), reg.signCount(), List.of()));

        // Advancing signCount (5 -> 6) -> succeeds
        String okAuth = buildAuthenticationResponseJson("chal4", ORIGIN, RP_ID, 0x01, 6L, USER_HANDLE, ecKeyPair);
        WebAuthnRestoreVerifier.VerifiedAuthentication verified = verifier.verifyAuthentication(
                okAuth, "chal4", RP_ID, reg.origin(), USER_HANDLE,
                reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), reg.signCount(), List.of());
        assertEquals(6L, verified.newSignCount());
    }

    @Test
    void verifyAuthentication_rejectsOriginOrUserHandleMismatch() throws Exception {
        String regJson = buildRegistrationResponseJson(CHALLENGE, ORIGIN, RP_ID, 0x41, 0L);
        WebAuthnRestoreVerifier.VerifiedRegistration reg = verifier.verifyRegistration(regJson, CHALLENGE, RP_ID, List.of());

        String differentOriginAuth = buildAuthenticationResponseJson(
                "chal5", "android:apk-key-hash:differentHash", RP_ID, 0x01, 0L, USER_HANDLE, ecKeyPair);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyAuthentication(differentOriginAuth, "chal5", RP_ID, reg.origin(), USER_HANDLE,
                        reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 0L, List.of()));

        String wrongUserHandleAuth = buildAuthenticationResponseJson(
                "chal6", ORIGIN, RP_ID, 0x01, 0L, "other-handle", ecKeyPair);
        assertThrows(WebAuthnRestoreVerifier.VerificationException.class,
                () -> verifier.verifyAuthentication(wrongUserHandleAuth, "chal6", RP_ID, reg.origin(), USER_HANDLE,
                        reg.publicKeySpkiBase64Url(), reg.publicKeyAlg(), 0L, List.of()));
    }

    // --- Test WebAuthn payload builders ---

    private String buildRegistrationResponseJson(
            String challenge,
            String origin,
            String rpId,
            int flags,
            long signCount
    ) throws Exception {
        byte[] clientDataBytes = jsonMapper.writeValueAsBytes(Map.of(
                "type", "webauthn.create",
                "challenge", challenge,
                "origin", origin
        ));
        byte[] coseKey = encodeCoseEc2PublicKey((ECPublicKey) ecKeyPair.getPublic());
        byte[] rpIdHash = WebAuthnRestoreVerifier.sha256(rpId.getBytes(StandardCharsets.UTF_8));
        byte[] aaguid = new byte[16];

        ByteBuffer authData = ByteBuffer.allocate(32 + 1 + 4 + 16 + 2 + credentialIdBytes.length + coseKey.length);
        authData.put(rpIdHash);
        authData.put((byte) flags);
        authData.putInt((int) signCount);
        authData.put(aaguid);
        authData.putShort((short) credentialIdBytes.length);
        authData.put(credentialIdBytes);
        authData.put(coseKey);

        byte[] attestationObject = encodeAttestationObject(authData.array());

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

    private String buildAuthenticationResponseJson(
            String challenge,
            String origin,
            String rpId,
            int flags,
            long signCount,
            String userHandle,
            KeyPair signingKeyPair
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
        Signature sig = Signature.getInstance("SHA256withECDSA");
        sig.initSign(signingKeyPair.getPrivate());
        sig.update(authDataBytes);
        sig.update(clientDataHash);
        byte[] signatureBytes = sig.sign();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(clientDataBytes));
        response.put("authenticatorData", WebAuthnRestoreVerifier.encodeBase64Url(authDataBytes));
        response.put("signature", WebAuthnRestoreVerifier.encodeBase64Url(signatureBytes));
        response.put("userHandle", userHandle);

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("id", credentialIdB64);
        root.put("rawId", credentialIdB64);
        root.put("type", "public-key");
        root.put("response", response);
        return jsonMapper.writeValueAsString(root);
    }

    static byte[] encodeAttestationObject(byte[] authData) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeCborHeader(out, 5, 3); // map of 3 entries
        writeCborText(out, "fmt");
        writeCborText(out, "none");
        writeCborText(out, "attStmt");
        writeCborHeader(out, 5, 0); // empty map
        writeCborText(out, "authData");
        writeCborBytes(out, authData);
        return out.toByteArray();
    }

    static byte[] encodeCoseEc2PublicKey(ECPublicKey key) {
        byte[] x = toFixed32(key.getW().getAffineX().toByteArray());
        byte[] y = toFixed32(key.getW().getAffineY().toByteArray());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeCborHeader(out, 5, 5); // map of 5 entries
        writeCborInt(out, 1);
        writeCborInt(out, 2); // kty = EC2
        writeCborInt(out, 3);
        writeCborInt(out, -7); // alg = ES256
        writeCborInt(out, -1);
        writeCborInt(out, 1); // crv = P-256
        writeCborInt(out, -2);
        writeCborBytes(out, x);
        writeCborInt(out, -3);
        writeCborBytes(out, y);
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
