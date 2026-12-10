package org.friesoft.porturl.security;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-JDK WebAuthn verifier for Android Credential Manager Restore Credentials.
 * Supports ES256 (COSE alg -7, ECDSA P-256) and RS256 (COSE alg -257), accepts silent assertions
 * where User Presence (UP) is true and User Verification (UV) is false, and validates
 * {@code android:apk-key-hash:...} origins.
 */
@Component
public class WebAuthnRestoreVerifier {

    public static final int COSE_ALG_ES256 = -7;
    public static final int COSE_ALG_RS256 = -257;
    public static final String ANDROID_ORIGIN_PREFIX = "android:apk-key-hash:";

    private static final String FIELD_RESPONSE = "response";
    private static final String FIELD_CLIENT_DATA_JSON = "clientDataJSON";
    private static final String FIELD_CHALLENGE = "challenge";
    private static final String FIELD_ORIGIN = "origin";
    private static final String FIELD_USER_HANDLE = "userHandle";
    private static final String FIELD_TYPE = "type";

    private static final int FLAG_USER_PRESENT = 0x01;
    private static final int FLAG_ATTESTED_CREDENTIAL_DATA = 0x40;
    private static final int MAX_CREDENTIAL_ID_BYTES = 384; // 384 bytes -> 512 unpadded Base64URL chars
    private static final int MAX_CBOR_COLLECTION_ENTRIES = 1024;

    private final JsonMapper jsonMapper;

    public WebAuthnRestoreVerifier(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public record VerifiedRegistration(
            String credentialId,
            String publicKeySpkiBase64Url,
            int publicKeyAlg,
            String origin,
            long signCount
    ) {
    }

    public record VerifiedAuthentication(
            String credentialId,
            long newSignCount
    ) {
    }

    public record ParsedAssertionHeader(
            String credentialId,
            String challenge,
            String origin,
            String userHandle
    ) {
    }

    public record AuthenticationExpectation(
            String expectedChallenge,
            String expectedRpId,
            String expectedOrigin,
            String expectedUserHandle,
            String storedPublicKeySpkiBase64Url,
            int storedAlg,
            long storedSignCount,
            List<String> allowedOrigins
    ) {
    }

    public static class VerificationException extends RuntimeException {
        public VerificationException(String message) {
            super(message);
        }

        public VerificationException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public VerifiedRegistration verifyRegistration(
            String registrationResponseJson,
            String expectedChallenge,
            String expectedRpId,
            List<String> allowedOrigins
    ) {
        JsonNode root = parseJson(registrationResponseJson, "registrationResponseJson");
        String credentialId = requireText(root, "id");
        JsonNode response = requireObject(root, FIELD_RESPONSE);
        String clientDataB64 = requireText(response, FIELD_CLIENT_DATA_JSON);
        String attestationObjectB64 = requireText(response, "attestationObject");

        byte[] clientDataBytes = decodeBase64Url(clientDataB64, FIELD_CLIENT_DATA_JSON);
        JsonNode clientData = parseJson(new String(clientDataBytes, StandardCharsets.UTF_8), FIELD_CLIENT_DATA_JSON);

        String type = requireText(clientData, FIELD_TYPE);
        if (!"webauthn.create".equals(type)) {
            throw new VerificationException("Unexpected clientDataJSON type: " + type);
        }

        String challenge = requireText(clientData, FIELD_CHALLENGE);
        if (!constantTimeEquals(challenge, expectedChallenge)) {
            throw new VerificationException("Challenge mismatch");
        }

        String origin = requireText(clientData, FIELD_ORIGIN);
        validateOrigin(origin, allowedOrigins);

        byte[] attestationBytes = decodeBase64Url(attestationObjectB64, "attestationObject");
        Map<Object, Object> attestationMap = decodeCborMap(attestationBytes, 0).asMap();
        byte[] authData = requireBytes(attestationMap, "authData");

        if (authData.length < 55) {
            throw new VerificationException("Authenticator data too short for attestation");
        }

        verifyRpIdHash(authData, expectedRpId);

        int flags = authData[32] & 0xFF;
        if ((flags & FLAG_USER_PRESENT) == 0) {
            throw new VerificationException("User presence (UP) flag not set");
        }
        if ((flags & FLAG_ATTESTED_CREDENTIAL_DATA) == 0) {
            throw new VerificationException("Attested credential data (AT) flag not set");
        }

        long signCount = readUint32(authData, 33);
        int credIdLen = ((authData[53] & 0xFF) << 8) | (authData[54] & 0xFF);
        if (credIdLen <= 0 || credIdLen > MAX_CREDENTIAL_ID_BYTES || 55 + credIdLen >= authData.length) {
            throw new VerificationException("Invalid credential ID length in authData");
        }

        byte[] credIdBytes = new byte[credIdLen];
        System.arraycopy(authData, 55, credIdBytes, 0, credIdLen);
        String encodedCredId = encodeBase64Url(credIdBytes);
        if (!constantTimeEquals(encodedCredId, credentialId)) {
            throw new VerificationException("Credential ID mismatch between response.id and authData");
        }

        int coseOffset = 55 + credIdLen;
        Map<Object, Object> coseKey = decodeCborMap(authData, coseOffset).asMap();
        CosePublicKey parsedKey = parseCosePublicKey(coseKey);

        return new VerifiedRegistration(
                credentialId,
                encodeBase64Url(parsedKey.publicKey().getEncoded()),
                parsedKey.alg(),
                origin,
                signCount
        );
    }

    public ParsedAssertionHeader parseAssertionHeader(String authenticationResponseJson) {
        JsonNode root = parseJson(authenticationResponseJson, "authenticationResponseJson");
        String credentialId = requireText(root, "id");
        JsonNode response = requireObject(root, FIELD_RESPONSE);
        String clientDataB64 = requireText(response, FIELD_CLIENT_DATA_JSON);
        String userHandle = response.hasNonNull(FIELD_USER_HANDLE) ? response.get(FIELD_USER_HANDLE).asString() : null;

        byte[] clientDataBytes = decodeBase64Url(clientDataB64, FIELD_CLIENT_DATA_JSON);
        JsonNode clientData = parseJson(new String(clientDataBytes, StandardCharsets.UTF_8), FIELD_CLIENT_DATA_JSON);

        String type = requireText(clientData, FIELD_TYPE);
        if (!"webauthn.get".equals(type)) {
            throw new VerificationException("Unexpected clientDataJSON type: " + type);
        }
        String challenge = requireText(clientData, FIELD_CHALLENGE);
        String origin = requireText(clientData, FIELD_ORIGIN);

        return new ParsedAssertionHeader(credentialId, challenge, origin, userHandle);
    }

    public VerifiedAuthentication verifyAuthentication(
            String authenticationResponseJson,
            AuthenticationExpectation expectation
    ) {
        JsonNode root = parseJson(authenticationResponseJson, "authenticationResponseJson");
        String credentialId = requireText(root, "id");
        JsonNode response = requireObject(root, FIELD_RESPONSE);
        String clientDataB64 = requireText(response, FIELD_CLIENT_DATA_JSON);
        String authenticatorDataB64 = requireText(response, "authenticatorData");
        String signatureB64 = requireText(response, "signature");
        String userHandle = response.hasNonNull(FIELD_USER_HANDLE) ? response.get(FIELD_USER_HANDLE).asString() : null;

        byte[] clientDataBytes = decodeBase64Url(clientDataB64, FIELD_CLIENT_DATA_JSON);
        JsonNode clientData = parseJson(new String(clientDataBytes, StandardCharsets.UTF_8), FIELD_CLIENT_DATA_JSON);

        String type = requireText(clientData, FIELD_TYPE);
        if (!"webauthn.get".equals(type)) {
            throw new VerificationException("Unexpected clientDataJSON type: " + type);
        }

        String challenge = requireText(clientData, FIELD_CHALLENGE);
        if (!constantTimeEquals(challenge, expectation.expectedChallenge())) {
            throw new VerificationException("Challenge mismatch");
        }

        String origin = requireText(clientData, FIELD_ORIGIN);
        validateOrigin(origin, expectation.allowedOrigins());
        if (!constantTimeEquals(origin, expectation.expectedOrigin())) {
            throw new VerificationException("Origin mismatch against registered credential");
        }

        if (userHandle != null && !userHandle.isBlank() && expectation.expectedUserHandle() != null
                && !constantTimeEquals(userHandle, expectation.expectedUserHandle())) {
            throw new VerificationException("User handle mismatch");
        }

        byte[] authenticatorData = decodeBase64Url(authenticatorDataB64, "authenticatorData");
        if (authenticatorData.length < 37) {
            throw new VerificationException("Authenticator data too short");
        }

        verifyRpIdHash(authenticatorData, expectation.expectedRpId());

        int flags = authenticatorData[32] & 0xFF;
        if ((flags & FLAG_USER_PRESENT) == 0) {
            throw new VerificationException("User presence (UP) flag not set");
        }
        // Note: User Verification (UV) flag is intentionally NOT required for Restore Credentials
        // because silent background restoration runs without biometric/PIN UI (uv = false).

        long newSignCount = readUint32(authenticatorData, 33);
        if ((expectation.storedSignCount() > 0 || newSignCount > 0) && newSignCount <= expectation.storedSignCount()) {
            throw new VerificationException("Signature counter did not advance");
        }

        byte[] signatureBytes = decodeBase64Url(signatureB64, "signature");
        byte[] clientDataHash = sha256(clientDataBytes);
        byte[] signedPayload = ByteBuffer.allocate(authenticatorData.length + clientDataHash.length)
                .put(authenticatorData)
                .put(clientDataHash)
                .array();

        verifySignature(expectation.storedPublicKeySpkiBase64Url(), expectation.storedAlg(), signedPayload, signatureBytes);

        return new VerifiedAuthentication(credentialId, newSignCount);
    }

    private void validateOrigin(String origin, List<String> allowedOrigins) {
        if (!origin.startsWith(ANDROID_ORIGIN_PREFIX) || origin.length() <= ANDROID_ORIGIN_PREFIX.length()) {
            throw new VerificationException("Invalid Android Restore Credential origin: " + origin);
        }
        if (allowedOrigins != null) {
            List<String> configured = allowedOrigins.stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .toList();
            if (!configured.isEmpty() && configured.stream().noneMatch(o -> constantTimeEquals(o, origin))) {
                throw new VerificationException("Origin is not in configured allowedOrigins");
            }
        }
    }

    private void verifyRpIdHash(byte[] authData, String expectedRpId) {
        byte[] expectedHash = sha256(expectedRpId.getBytes(StandardCharsets.UTF_8));
        byte[] actualHash = new byte[32];
        System.arraycopy(authData, 0, actualHash, 0, 32);
        if (!MessageDigest.isEqual(expectedHash, actualHash)) {
            throw new VerificationException("rpIdHash mismatch for rpId=" + expectedRpId);
        }
    }

    private void verifySignature(String spkiBase64Url, int alg, byte[] signedPayload, byte[] signatureBytes) {
        String keyAlgorithm = switch (alg) {
            case COSE_ALG_ES256 -> "EC";
            case COSE_ALG_RS256 -> "RSA";
            default -> throw new VerificationException("Unsupported COSE algorithm: " + alg);
        };
        String sigAlgorithm = switch (alg) {
            case COSE_ALG_ES256 -> "SHA256withECDSA";
            case COSE_ALG_RS256 -> "SHA256withRSA";
            default -> throw new VerificationException("Unsupported COSE algorithm: " + alg);
        };
        try {
            byte[] spkiBytes = decodeBase64Url(spkiBase64Url, "publicKeySpki");
            PublicKey publicKey = KeyFactory.getInstance(keyAlgorithm).generatePublic(new X509EncodedKeySpec(spkiBytes));
            Signature verifier = Signature.getInstance(sigAlgorithm);
            verifier.initVerify(publicKey);
            verifier.update(signedPayload);
            if (!verifier.verify(signatureBytes)) {
                throw new VerificationException("Invalid WebAuthn assertion signature");
            }
        } catch (VerificationException e) {
            throw e;
        } catch (Exception e) {
            throw new VerificationException("Failed to verify WebAuthn assertion signature", e);
        }
    }

    private record CosePublicKey(PublicKey publicKey, int alg) {
    }

    private CosePublicKey parseCosePublicKey(Map<Object, Object> coseKey) {
        long kty = requireLong(coseKey, 1L, "kty");
        int alg = (int) requireLong(coseKey, 3L, "alg");

        if (kty == 2L && alg == COSE_ALG_ES256) {
            long crv = requireLong(coseKey, -1L, "crv");
            if (crv != 1L) {
                throw new VerificationException("Unsupported EC curve (expected P-256 / crv=1): " + crv);
            }
            byte[] x = requireBytes(coseKey, -2L);
            byte[] y = requireBytes(coseKey, -3L);
            try {
                AlgorithmParameters params = AlgorithmParameters.getInstance("EC");
                params.init(new ECGenParameterSpec("secp256r1"));
                ECParameterSpec ecSpec = params.getParameterSpec(ECParameterSpec.class);
                ECPoint point = new ECPoint(new BigInteger(1, x), new BigInteger(1, y));
                PublicKey key = KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, ecSpec));
                return new CosePublicKey(key, COSE_ALG_ES256);
            } catch (Exception e) {
                throw new VerificationException("Failed to construct EC P-256 public key from COSE_Key", e);
            }
        }

        if (kty == 3L && alg == COSE_ALG_RS256) {
            byte[] n = requireBytes(coseKey, -1L);
            byte[] e = requireBytes(coseKey, -2L);
            try {
                RSAPublicKeySpec spec = new RSAPublicKeySpec(new BigInteger(1, n), new BigInteger(1, e));
                PublicKey key = KeyFactory.getInstance("RSA").generatePublic(spec);
                return new CosePublicKey(key, COSE_ALG_RS256);
            } catch (Exception ex) {
                throw new VerificationException("Failed to construct RSA public key from COSE_Key", ex);
            }
        }

        throw new VerificationException("Unsupported COSE key type/algorithm: kty=" + kty + ", alg=" + alg);
    }

    private JsonNode parseJson(String raw, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new VerificationException(fieldName + " is blank");
        }
        try {
            return jsonMapper.readTree(raw);
        } catch (Exception e) {
            throw new VerificationException("Invalid JSON in " + fieldName, e);
        }
    }

    private JsonNode requireObject(JsonNode parent, String field) {
        JsonNode node = parent.get(field);
        if (node == null || !node.isObject()) {
            throw new VerificationException("Missing required object field: " + field);
        }
        return node;
    }

    private String requireText(JsonNode parent, String field) {
        JsonNode node = parent.get(field);
        if (node == null || !node.isString() || node.asString().isBlank()) {
            throw new VerificationException("Missing required text field: " + field);
        }
        return node.asString();
    }

    public static byte[] decodeBase64Url(String value, String fieldName) {
        try {
            return Base64.getUrlDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw new VerificationException("Invalid Base64URL in " + fieldName, e);
        }
    }

    public static String encodeBase64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static long readUint32(byte[] data, int offset) {
        return ((long) (data[offset] & 0xFF) << 24)
                | ((long) (data[offset + 1] & 0xFF) << 16)
                | ((long) (data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFF);
    }

    private static byte[] requireBytes(Map<Object, Object> map, Object key) {
        Object val = map.get(key);
        if (!(val instanceof byte[] bytes)) {
            throw new VerificationException("Missing or invalid byte string in CBOR map for key: " + key);
        }
        return bytes;
    }

    private static long requireLong(Map<Object, Object> map, long key, String name) {
        Object val = map.get(key);
        if (!(val instanceof Number num)) {
            throw new VerificationException("Missing or invalid integer in COSE map for " + name + " (" + key + ")");
        }
        return num.longValue();
    }

    // --- Minimal RFC 8949 CBOR Decoder (GraalVM Native Image friendly, zero reflection) ---

    private record CborResult(Object value, int nextOffset) {
        @SuppressWarnings("unchecked")
        Map<Object, Object> asMap() {
            if (!(value instanceof Map<?, ?> map)) {
                throw new VerificationException("Expected CBOR map");
            }
            return (Map<Object, Object>) map;
        }
    }

    CborResult decodeCborMap(byte[] data, int offset) {
        CborResult result = decodeCborItem(data, offset, 0);
        if (!(result.value() instanceof Map<?, ?>)) {
            throw new VerificationException("Expected CBOR map at offset " + offset);
        }
        return result;
    }

    private CborResult decodeCborItem(byte[] data, int offset, int depth) {
        if (depth > 16) {
            throw new VerificationException("CBOR nesting depth exceeded");
        }
        if (offset >= data.length) {
            throw new VerificationException("Unexpected end of CBOR input");
        }
        int initial = data[offset] & 0xFF;
        int majorType = initial >>> 5;
        int additionalInfo = initial & 0x1F;
        int pos = offset + 1;

        if (additionalInfo == 31) {
            return decodeIndefiniteCbor(data, pos, majorType, depth);
        }

        LengthRead lenRead = readCborArgument(data, pos, additionalInfo);
        long arg = lenRead.value();
        pos = lenRead.nextOffset();

        return switch (majorType) {
            case 0 -> new CborResult(arg, pos);
            case 1 -> new CborResult(-1L - arg, pos);
            case 2 -> {
                int len = toSafeIntLength(arg, data.length - pos);
                byte[] bytes = new byte[len];
                System.arraycopy(data, pos, bytes, 0, len);
                yield new CborResult(bytes, pos + len);
            }
            case 3 -> {
                int len = toSafeIntLength(arg, data.length - pos);
                String text = new String(data, pos, len, StandardCharsets.UTF_8);
                yield new CborResult(text, pos + len);
            }
            case 4 -> {
                int count = toSafeIntLength(arg, 1024);
                List<Object> list = new ArrayList<>(count);
                int cur = pos;
                for (int i = 0; i < count; i++) {
                    CborResult elem = decodeCborItem(data, cur, depth + 1);
                    list.add(elem.value());
                    cur = elem.nextOffset();
                }
                yield new CborResult(list, cur);
            }
            case 5 -> {
                int count = toSafeIntLength(arg, 1024);
                Map<Object, Object> map = LinkedHashMap.newLinkedHashMap(count);
                int cur = pos;
                for (int i = 0; i < count; i++) {
                    CborResult key = decodeCborItem(data, cur, depth + 1);
                    CborResult val = decodeCborItem(data, key.nextOffset(), depth + 1);
                    map.put(key.value(), val.value());
                    cur = val.nextOffset();
                }
                yield new CborResult(map, cur);
            }
            case 6 -> decodeCborItem(data, pos, depth + 1);
            case 7 -> decodeSimpleValue(additionalInfo, pos);
            default -> throw new VerificationException("Unsupported CBOR major type: " + majorType);
        };
    }

    private CborResult decodeIndefiniteCbor(byte[] data, int pos, int majorType, int depth) {
        int cur = pos;
        if (majorType == 4) {
            List<Object> list = new ArrayList<>();
            while (cur < data.length && (data[cur] & 0xFF) != 0xFF) {
                if (list.size() >= MAX_CBOR_COLLECTION_ENTRIES) {
                    throw new VerificationException("Indefinite CBOR array exceeds maximum length");
                }
                CborResult elem = decodeCborItem(data, cur, depth + 1);
                list.add(elem.value());
                cur = elem.nextOffset();
            }
            if (cur >= data.length) {
                throw new VerificationException("Unterminated indefinite CBOR array");
            }
            return new CborResult(list, cur + 1);
        }
        if (majorType == 5) {
            Map<Object, Object> map = new LinkedHashMap<>();
            while (cur < data.length && (data[cur] & 0xFF) != 0xFF) {
                if (map.size() >= MAX_CBOR_COLLECTION_ENTRIES) {
                    throw new VerificationException("Indefinite CBOR map exceeds maximum length");
                }
                CborResult key = decodeCborItem(data, cur, depth + 1);
                if (!(key.value() instanceof String) && !(key.value() instanceof Long)) {
                    throw new VerificationException("Indefinite CBOR map key must be a text string or integer");
                }
                CborResult val = decodeCborItem(data, key.nextOffset(), depth + 1);
                map.put(key.value(), val.value());
                cur = val.nextOffset();
            }
            if (cur >= data.length) {
                throw new VerificationException("Unterminated indefinite CBOR map");
            }
            return new CborResult(map, cur + 1);
        }
        throw new VerificationException("Unsupported indefinite CBOR major type: " + majorType);
    }

    private CborResult decodeSimpleValue(int additionalInfo, int pos) {
        return switch (additionalInfo) {
            case 20 -> new CborResult(Boolean.FALSE, pos);
            case 21 -> new CborResult(Boolean.TRUE, pos);
            case 22, 23 -> new CborResult(null, pos);
            default -> new CborResult(additionalInfo, pos);
        };
    }

    private record LengthRead(long value, int nextOffset) {
    }

    private LengthRead readCborArgument(byte[] data, int pos, int additionalInfo) {
        if (additionalInfo < 24) {
            return new LengthRead(additionalInfo, pos);
        }
        return switch (additionalInfo) {
            case 24 -> {
                requireAvailable(data, pos, 1);
                yield new LengthRead(data[pos] & 0xFFL, pos + 1);
            }
            case 25 -> {
                requireAvailable(data, pos, 2);
                long v = ((data[pos] & 0xFFL) << 8) | (data[pos + 1] & 0xFFL);
                yield new LengthRead(v, pos + 2);
            }
            case 26 -> {
                requireAvailable(data, pos, 4);
                yield new LengthRead(readUint32(data, pos), pos + 4);
            }
            case 27 -> {
                requireAvailable(data, pos, 8);
                long v = ByteBuffer.wrap(data, pos, 8).getLong();
                yield new LengthRead(v, pos + 8);
            }
            default -> throw new VerificationException("Invalid CBOR additionalInfo: " + additionalInfo);
        };
    }

    private static void requireAvailable(byte[] data, int pos, int needed) {
        if (pos + needed > data.length) {
            throw new VerificationException("Truncated CBOR input");
        }
    }

    private static int toSafeIntLength(long value, int maxAllowed) {
        if (value < 0 || value > maxAllowed) {
            throw new VerificationException("Invalid CBOR length: " + value);
        }
        return (int) value;
    }
}
