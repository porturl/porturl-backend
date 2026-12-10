package org.friesoft.porturl.service;

import jakarta.ws.rs.NotFoundException;
import org.friesoft.porturl.config.CacheConfig;
import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.dto.RestoreCredentialOptionsResponse;
import org.friesoft.porturl.dto.RestoreCredentialRegistrationResponse;
import org.friesoft.porturl.dto.RestoredSessionResponse;
import org.friesoft.porturl.entities.RestoreCredential;
import org.friesoft.porturl.entities.RestoreSessionToken;
import org.friesoft.porturl.entities.RestoreSigningKey;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.RestoreCredentialRepository;
import org.friesoft.porturl.repositories.RestoreSessionTokenRepository;
import org.friesoft.porturl.repositories.RestoreSigningKeyRepository;
import org.friesoft.porturl.security.RestoreSessionJwtService;
import org.friesoft.porturl.security.WebAuthnRestoreVerifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.UserRepresentation;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RestoreCredentialServiceTest {

    @Mock
    private RestoreCredentialRepository credentialRepository;
    @Mock
    private RestoreSessionTokenRepository sessionTokenRepository;
    @Mock
    private RestoreSigningKeyRepository signingKeyRepository;
    @Mock
    private UserService userService;
    @Mock
    private Keycloak keycloakAdminClient;
    @Mock
    private RealmResource realmResource;
    @Mock
    private UsersResource usersResource;
    @Mock
    private UserResource userResource;

    private JsonMapper jsonMapper;
    private PorturlProperties properties;
    private RestoreSessionJwtService sessionJwtService;
    private RestoreCredentialService service;

    private final Map<String, RestoreCredential> storedCreds = new ConcurrentHashMap<>();
    private final Map<String, RestoreSessionToken> storedTokens = new ConcurrentHashMap<>();
    private final AtomicReference<RestoreSigningKey> storedSigningKey = new AtomicReference<>();

    private User testUser;

    @BeforeEach
    void setUp() {
        jsonMapper = new JsonMapper();
        properties = new PorturlProperties();
        properties.getKeycloak().setRealm("porturl-local");
        CacheManager cacheManager = new CacheConfig().cacheManager();
        WebAuthnRestoreVerifier verifier = new WebAuthnRestoreVerifier(jsonMapper);
        sessionJwtService = new RestoreSessionJwtService(signingKeyRepository, properties);
        service = new RestoreCredentialService(
                credentialRepository,
                sessionTokenRepository,
                userService,
                verifier,
                sessionJwtService,
                cacheManager,
                properties,
                jsonMapper,
                keycloakAdminClient
        );

        UserRepresentation enabledRep = new UserRepresentation();
        enabledRep.setId("kc-alice-123");
        enabledRep.setEnabled(true);
        lenient().when(keycloakAdminClient.realm("porturl-local")).thenReturn(realmResource);
        lenient().when(realmResource.users()).thenReturn(usersResource);
        lenient().when(usersResource.get("kc-alice-123")).thenReturn(userResource);
        lenient().when(userResource.toRepresentation()).thenReturn(enabledRep);

        testUser = new User();
        testUser.setId(42L);
        testUser.setUsername("alice");
        testUser.setEmail("alice@example.com");
        testUser.setFirstName("Alice");
        testUser.setLastName("Smith");
        testUser.setProviderUserId("kc-alice-123");

        lenient().when(signingKeyRepository.findById(RestoreSigningKey.SINGLETON_ID))
                .thenAnswer(inv -> Optional.ofNullable(storedSigningKey.get()));
        lenient().when(signingKeyRepository.save(any(RestoreSigningKey.class))).thenAnswer(inv -> {
            RestoreSigningKey k = inv.getArgument(0);
            storedSigningKey.set(k);
            return k;
        });

        lenient().when(credentialRepository.save(any(RestoreCredential.class))).thenAnswer(inv -> {
            RestoreCredential c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId((long) (storedCreds.size() + 1));
            }
            storedCreds.put(c.getCredentialId(), c);
            return c;
        });
        lenient().when(credentialRepository.findByCredentialId(any())).thenAnswer(inv ->
                Optional.ofNullable(storedCreds.get(inv.getArgument(0))));
        lenient().when(credentialRepository.findByUserIdAndRevokedFalseOrderByLastUsedAtAsc(any())).thenAnswer(inv -> {
            Long uid = inv.getArgument(0);
            return storedCreds.values().stream()
                    .filter(c -> !c.isRevoked() && c.getUser().getId().equals(uid))
                    .sorted(Comparator.comparing(RestoreCredential::getLastUsedAt))
                    .toList();
        });

        lenient().when(sessionTokenRepository.save(any(RestoreSessionToken.class))).thenAnswer(inv -> {
            RestoreSessionToken t = inv.getArgument(0);
            storedTokens.put(t.getTokenHash(), t);
            return t;
        });
        lenient().when(sessionTokenRepository.findByTokenHash(any())).thenAnswer(inv ->
                Optional.ofNullable(storedTokens.get(inv.getArgument(0))));
        lenient().when(sessionTokenRepository.revokeByCredentialId(any())).thenAnswer(inv -> {
            String cid = inv.getArgument(0);
            int count = 0;
            for (RestoreSessionToken t : storedTokens.values()) {
                if (cid.equals(t.getCredentialId()) && !t.isRevoked()) {
                    t.setRevoked(true);
                    count++;
                }
            }
            return count;
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void fullLifecycle_registerAuthenticateRefreshAndRevoke() throws Exception {
        // 1. Authenticated user registers restore credential
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "kc-alice-123",
                        "token",
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("APP_GRAFANA_ACCESS"))
                )
        );
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.of(testUser));

        RestoreCredentialOptionsResponse regOptionsResp = service.createRegistrationOptions("portal.example.com");
        JsonNode regOptions = jsonMapper.readTree(regOptionsResp.getOptionsJson());
        String regChallenge = regOptions.get("challenge").asString();
        String rpId = regOptions.get("rp").get("id").asString();
        String userHandle = regOptions.get("user").get("id").asString();
        assertEquals("portal.example.com", rpId);

        KeyPair keyPair = generateEcKeyPair();
        byte[] credIdBytes = "device-1-restore-key".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credIdBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";

        String regResponseJson = buildRegistrationJson(credIdBytes, regChallenge, origin, rpId, keyPair);
        RestoreCredentialRegistrationResponse registered = service.verifyRegistration(regResponseJson);
        assertEquals(credIdB64, registered.getCredentialId());
        assertEquals(RestoreCredential.TYPE_RESTORE_KEY, storedCreds.get(credIdB64).getCredentialType());

        // 2. Unauthenticated new phone authenticates silently with transferred restore credential
        SecurityContextHolder.clearContext();
        RestoreCredentialOptionsResponse authOptionsResp = service.createAuthenticationOptions("portal.example.com");
        JsonNode authOptions = jsonMapper.readTree(authOptionsResp.getOptionsJson());
        String authChallenge = authOptions.get("challenge").asString();
        assertEquals("discouraged", authOptions.get("userVerification").asString());

        String authResponseJson = buildAuthenticationJson(credIdB64, authChallenge, origin, rpId, userHandle, keyPair);
        RestoredSessionResponse session = service.verifyAuthentication(authResponseJson);

        assertEquals("Bearer", session.getTokenType());
        assertNotNull(session.getAccessToken());
        assertNotNull(session.getRefreshToken());
        assertEquals(credIdB64, session.getCredentialId());

        // Verify issued JWT decodes cleanly and preserves user claims & authorities
        Jwt decoded = sessionJwtService.getJwtDecoder().decode(session.getAccessToken());
        assertEquals("kc-alice-123", decoded.getSubject());
        assertEquals("alice", decoded.getClaimAsString("preferred_username"));
        assertEquals(RestoreSessionJwtService.RESTORE_SESSION_ISSUER, decoded.getClaimAsString("iss"));
        assertTrue(decoded.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES).contains("ROLE_ADMIN"));

        // 3. Refresh rotates token and invalidates the previous refresh token
        RestoredSessionResponse refreshed = service.refreshRestoredSession(session.getRefreshToken());
        assertNotEquals(session.getRefreshToken(), refreshed.getRefreshToken());
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(session.getRefreshToken()));

        // 4. Revoke invalidates both the restore credential and active refresh token
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("kc-alice-123", "token", List.of()));
        service.revoke(credIdB64, refreshed.getRefreshToken());

        assertTrue(storedCreds.get(credIdB64).isRevoked());
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(refreshed.getRefreshToken()));

        // Subsequent authentication with revoked credential must be rejected
        SecurityContextHolder.clearContext();
        String authChallenge2 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        String authResponse2 = buildAuthenticationJson(credIdB64, authChallenge2, origin, rpId, userHandle, keyPair);
        assertThrows(ResponseStatusException.class, () -> service.verifyAuthentication(authResponse2));
    }

    @Test
    void resolveRpId_fallsBackToDefaultForIpAddressesAndUsesConfiguredOverride() {
        assertEquals("org.friesoft.porturl", service.resolveRpId("192.168.1.50"));
        assertEquals("org.friesoft.porturl", service.resolveRpId("[::1]"));
        assertEquals("portal.home.arpa", service.resolveRpId("portal.home.arpa:8443"));

        properties.getAuth().getRestoreCredentials().setRpId("custom.rp.example");
        assertEquals("custom.rp.example", service.resolveRpId("portal.home.arpa"));
    }

    @Test
    void verifyAuthentication_rejectsAndRevokesWhenUserDisabledInKeycloak() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("kc-alice-123", "token", List.of()));
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);

        JsonNode regOptions = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String regChallenge = regOptions.get("challenge").asString();
        String rpId = regOptions.get("rp").get("id").asString();
        String userHandle = regOptions.get("user").get("id").asString();

        KeyPair keyPair = generateEcKeyPair();
        byte[] credIdBytes = "disabled-user-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credIdBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(credIdBytes, regChallenge, origin, rpId, keyPair));

        // Disable user in Keycloak
        UserRepresentation disabledRep = new UserRepresentation();
        disabledRep.setId("kc-alice-123");
        disabledRep.setEnabled(false);
        when(userResource.toRepresentation()).thenReturn(disabledRep);

        SecurityContextHolder.clearContext();
        String authChallenge = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        String authJson = buildAuthenticationJson(credIdB64, authChallenge, origin, rpId, userHandle, keyPair);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.verifyAuthentication(authJson));
        assertEquals(401, ex.getStatusCode().value());
        assertTrue(storedCreds.get(credIdB64).isRevoked());
    }

    @Test
    void refreshRestoredSession_rejectsAndRevokesWhenUserDeletedInKeycloak() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("kc-alice-123", "token", List.of()));
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);

        JsonNode regOptions = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String regChallenge = regOptions.get("challenge").asString();
        String rpId = regOptions.get("rp").get("id").asString();
        String userHandle = regOptions.get("user").get("id").asString();

        KeyPair keyPair = generateEcKeyPair();
        byte[] credIdBytes = "deleted-user-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credIdBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(credIdBytes, regChallenge, origin, rpId, keyPair));

        SecurityContextHolder.clearContext();
        String authChallenge = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, authChallenge, origin, rpId, userHandle, keyPair));

        // User is later deleted from Keycloak
        when(userResource.toRepresentation()).thenThrow(new NotFoundException("User not found"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.refreshRestoredSession(session.getRefreshToken()));
        assertEquals(401, ex.getStatusCode().value());
        assertTrue(storedCreds.get(credIdB64).isRevoked());
    }

    private KeyPair generateEcKeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        return kpg.generateKeyPair();
    }

    private String buildRegistrationJson(
            byte[] credIdBytes,
            String challenge,
            String origin,
            String rpId,
            KeyPair keyPair
    ) throws Exception {
        byte[] clientDataBytes = jsonMapper.writeValueAsBytes(Map.of(
                "type", "webauthn.create",
                "challenge", challenge,
                "origin", origin
        ));
        byte[] coseKey = encodeCoseEc2((ECPublicKey) keyPair.getPublic());
        byte[] rpIdHash = WebAuthnRestoreVerifier.sha256(rpId.getBytes(StandardCharsets.UTF_8));
        ByteBuffer authData = ByteBuffer.allocate(32 + 1 + 4 + 16 + 2 + credIdBytes.length + coseKey.length);
        authData.put(rpIdHash);
        authData.put((byte) 0x41);
        authData.putInt(0);
        authData.put(new byte[16]);
        authData.putShort((short) credIdBytes.length);
        authData.put(credIdBytes);
        authData.put(coseKey);

        byte[] attestationObj = encodeAttestation(authData.array());
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credIdBytes);

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("id", credIdB64);
        root.put("type", "public-key");
        root.put("response", Map.of(
                "clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(clientDataBytes),
                "attestationObject", WebAuthnRestoreVerifier.encodeBase64Url(attestationObj)
        ));
        return jsonMapper.writeValueAsString(root);
    }

    private String buildAuthenticationJson(
            String credIdB64,
            String challenge,
            String origin,
            String rpId,
            String userHandle,
            KeyPair keyPair
    ) throws Exception {
        byte[] clientDataBytes = jsonMapper.writeValueAsBytes(Map.of(
                "type", "webauthn.get",
                "challenge", challenge,
                "origin", origin
        ));
        ByteBuffer authData = ByteBuffer.allocate(37);
        authData.put(WebAuthnRestoreVerifier.sha256(rpId.getBytes(StandardCharsets.UTF_8)));
        authData.put((byte) 0x01); // UP=true, UV=false
        authData.putInt(0);
        byte[] authDataBytes = authData.array();

        Signature sig = Signature.getInstance("SHA256withECDSA");
        sig.initSign(keyPair.getPrivate());
        sig.update(authDataBytes);
        sig.update(WebAuthnRestoreVerifier.sha256(clientDataBytes));

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("id", credIdB64);
        root.put("type", "public-key");
        root.put("response", Map.of(
                "clientDataJSON", WebAuthnRestoreVerifier.encodeBase64Url(clientDataBytes),
                "authenticatorData", WebAuthnRestoreVerifier.encodeBase64Url(authDataBytes),
                "signature", WebAuthnRestoreVerifier.encodeBase64Url(sig.sign()),
                "userHandle", userHandle
        ));
        return jsonMapper.writeValueAsString(root);
    }

    private static byte[] encodeAttestation(byte[] authData) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeHeader(out, 5, 2);
        writeText(out, "fmt");
        writeText(out, "none");
        writeText(out, "authData");
        writeBytes(out, authData);
        return out.toByteArray();
    }

    private static byte[] encodeCoseEc2(ECPublicKey key) {
        byte[] x = toFixed32(key.getW().getAffineX().toByteArray());
        byte[] y = toFixed32(key.getW().getAffineY().toByteArray());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeHeader(out, 5, 5);
        writeInt(out, 1);
        writeInt(out, 2);
        writeInt(out, 3);
        writeInt(out, -7);
        writeInt(out, -1);
        writeInt(out, 1);
        writeInt(out, -2);
        writeBytes(out, x);
        writeInt(out, -3);
        writeBytes(out, y);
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

    private static void writeHeader(ByteArrayOutputStream out, int major, long val) {
        int p = major << 5;
        if (val < 24) {
            out.write(p | (int) val);
        } else if (val < 256) {
            out.write(p | 24);
            out.write((int) val);
        } else {
            out.write(p | 25);
            out.write((int) (val >> 8));
            out.write((int) (val & 0xFF));
        }
    }

    private static void writeInt(ByteArrayOutputStream out, long val) {
        if (val >= 0) writeHeader(out, 0, val);
        else writeHeader(out, 1, -1L - val);
    }

    private static void writeBytes(ByteArrayOutputStream out, byte[] b) {
        writeHeader(out, 2, b.length);
        out.writeBytes(b);
    }

    private static void writeText(ByteArrayOutputStream out, String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        writeHeader(out, 3, b.length);
        out.writeBytes(b);
    }
}
