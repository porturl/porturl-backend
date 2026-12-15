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
import org.friesoft.porturl.repositories.UserRepository;
import org.friesoft.porturl.security.RestoreSessionJwtService;
import org.friesoft.porturl.security.WebAuthnRestoreVerifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.ClientsResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.RoleMappingResource;
import org.keycloak.admin.client.resource.RoleScopeResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.ClientMappingsRepresentation;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.MappingsRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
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
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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
    private UserRepository userRepository;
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
    @Mock
    private RoleMappingResource defaultRoleMapping;
    @Mock
    private RoleScopeResource defaultRealmLevel;

    private JsonMapper jsonMapper;
    private PorturlProperties properties;
    private CacheManager cacheManager;
    private WebAuthnRestoreVerifier verifier;
    private RestoreSessionJwtService sessionJwtService;
    private RestoreCredentialService service;

    private final Map<String, RestoreCredential> storedCreds = new ConcurrentHashMap<>();
    private final Map<String, RestoreSessionToken> storedTokens = new ConcurrentHashMap<>();
    private final AtomicLong tokenIdSeq = new AtomicLong(1L);
    private final AtomicReference<RestoreSigningKey> storedSigningKey = new AtomicReference<>();

    private User testUser;

    @BeforeEach
    void setUp() {
        jsonMapper = new JsonMapper();
        properties = new PorturlProperties();
        properties.getKeycloak().setRealm("porturl-local");
        cacheManager = new CacheConfig().cacheManager();
        verifier = new WebAuthnRestoreVerifier(jsonMapper);
        sessionJwtService = new RestoreSessionJwtService(signingKeyRepository, properties);
        service = new RestoreCredentialService(
                credentialRepository,
                sessionTokenRepository,
                userRepository,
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
        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        RoleRepresentation userRole = new RoleRepresentation();
        userRole.setName("user");
        RoleRepresentation grafanaRole = new RoleRepresentation();
        grafanaRole.setName("APP_GRAFANA_ACCESS");
        MappingsRepresentation defaultMappings = new MappingsRepresentation();
        defaultMappings.setRealmMappings(List.of(adminRole, userRole, grafanaRole));
        defaultMappings.setClientMappings(Map.of());

        lenient().when(keycloakAdminClient.realm("porturl-local")).thenReturn(realmResource);
        lenient().when(realmResource.users()).thenReturn(usersResource);
        lenient().when(usersResource.get("kc-alice-123")).thenReturn(userResource);
        lenient().when(userResource.toRepresentation()).thenReturn(enabledRep);
        lenient().when(userResource.roles()).thenReturn(defaultRoleMapping);
        lenient().when(defaultRoleMapping.realmLevel()).thenReturn(defaultRealmLevel);
        lenient().when(defaultRealmLevel.listEffective()).thenReturn(List.of(adminRole, userRole, grafanaRole));
        lenient().when(defaultRoleMapping.getAll()).thenReturn(defaultMappings);

        testUser = new User();
        testUser.setId(42L);
        testUser.setUsername("alice");
        testUser.setEmail("alice@example.com");
        testUser.setFirstName("Alice");
        testUser.setLastName("Smith");
        testUser.setProviderUserId("kc-alice-123");
        lenient().when(userRepository.findByIdForUpdate(any())).thenReturn(Optional.of(testUser));

        lenient().when(signingKeyRepository.findById(RestoreSigningKey.SINGLETON_ID))
                .thenAnswer(_ -> Optional.ofNullable(storedSigningKey.get()));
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
        lenient().doAnswer(inv -> {
            RestoreCredential c = inv.getArgument(0);
            storedCreds.remove(c.getCredentialId());
            return null;
        }).when(credentialRepository).delete(any(RestoreCredential.class));
        lenient().when(credentialRepository.findByCredentialId(any())).thenAnswer(inv ->
                Optional.ofNullable(storedCreds.get(inv.getArgument(0))));
        lenient().when(credentialRepository.findByCredentialIdForUpdate(any())).thenAnswer(inv ->
                Optional.ofNullable(storedCreds.get(inv.getArgument(0))));
        lenient().when(credentialRepository.findCredentialIdsByUserIdAndExpiresAtBefore(any(), any())).thenAnswer(inv -> {
            Long uid = inv.getArgument(0);
            Instant cutoff = inv.getArgument(1);
            return storedCreds.values().stream()
                    .filter(c -> c.getUser().getId().equals(uid) && c.getExpiresAt().isBefore(cutoff))
                    .map(RestoreCredential::getCredentialId)
                    .toList();
        });
        lenient().when(credentialRepository.findCredentialIdsByExpiresAtBefore(any())).thenAnswer(inv -> {
            Instant cutoff = inv.getArgument(0);
            return storedCreds.values().stream()
                    .filter(c -> c.getExpiresAt().isBefore(cutoff))
                    .map(RestoreCredential::getCredentialId)
                    .toList();
        });
        lenient().when(credentialRepository.findByUserIdAndRevokedFalseOrderByLastUsedAtAsc(any())).thenAnswer(inv -> {
            Long uid = inv.getArgument(0);
            return storedCreds.values().stream()
                    .filter(c -> !c.isRevoked() && c.getUser().getId().equals(uid))
                    .sorted(Comparator.comparing(RestoreCredential::getLastUsedAt))
                    .toList();
        });
        lenient().when(credentialRepository.findActiveByUserIdForUpdateOrderByCredentialIdAsc(any())).thenAnswer(inv -> {
            Long uid = inv.getArgument(0);
            return storedCreds.values().stream()
                    .filter(c -> !c.isRevoked() && c.getUser().getId().equals(uid))
                    .sorted(Comparator.comparing(RestoreCredential::getCredentialId))
                    .toList();
        });

        lenient().when(sessionTokenRepository.save(any(RestoreSessionToken.class))).thenAnswer(inv -> {
            RestoreSessionToken t = inv.getArgument(0);
            if (t.getId() == null) {
                t.setId(tokenIdSeq.getAndIncrement());
            }
            storedTokens.put(t.getTokenHash(), t);
            return t;
        });
        lenient().when(sessionTokenRepository.findByTokenHash(any())).thenAnswer(inv ->
                Optional.ofNullable(storedTokens.get(inv.getArgument(0))));
        lenient().when(sessionTokenRepository.markRevokedIfActive(any(), any())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            Instant now = inv.getArgument(1);
            synchronized (storedTokens) {
                for (RestoreSessionToken t : storedTokens.values()) {
                    if (id != null && id.equals(t.getId()) && !t.isRevoked() && t.getExpiresAt().isAfter(now)) {
                        t.setRevoked(true);
                        return 1;
                    }
                }
                return 0;
            }
        });
        lenient().when(sessionTokenRepository.revokeByCredentialId(any())).thenAnswer(inv -> {
            String cid = inv.getArgument(0);
            int count = 0;
            synchronized (storedTokens) {
                for (RestoreSessionToken t : storedTokens.values()) {
                    if (cid.equals(t.getCredentialId()) && !t.isRevoked()) {
                        t.setRevoked(true);
                        count++;
                    }
                }
            }
            return count;
        });
        lenient().when(sessionTokenRepository.revokeByCredentialIdAndEnrollmentId(any(), any())).thenAnswer(inv -> {
            String cid = inv.getArgument(0);
            String enrollmentId = inv.getArgument(1);
            int count = 0;
            synchronized (storedTokens) {
                for (RestoreSessionToken t : storedTokens.values()) {
                    if (cid.equals(t.getCredentialId())
                            && java.util.Objects.equals(t.getEnrollmentId(), enrollmentId)
                            && !t.isRevoked()) {
                        t.setRevoked(true);
                        count++;
                    }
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

        // Unauthenticated new phone authenticates silently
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

        Jwt decoded = sessionJwtService.getJwtDecoder().decode(session.getAccessToken());
        assertEquals("kc-alice-123", decoded.getSubject());
        assertEquals("alice", decoded.getClaimAsString("preferred_username"));
        assertEquals(RestoreSessionJwtService.RESTORE_SESSION_ISSUER, decoded.getClaimAsString("iss"));
        assertTrue(decoded.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES).contains("ROLE_ADMIN"));

        // Refresh rotates token and invalidates the previous refresh token
        String oldRefreshToken = session.getRefreshToken();
        RestoredSessionResponse refreshed = service.refreshRestoredSession(oldRefreshToken);
        String newRefreshToken = refreshed.getRefreshToken();
        assertNotEquals(oldRefreshToken, newRefreshToken);
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(oldRefreshToken));

        // Revoke invalidates both the restore credential and active refresh token
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("kc-alice-123", "token", List.of()));
        service.revoke(credIdB64, newRefreshToken);

        assertTrue(storedCreds.get(credIdB64).isRevoked());
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(newRefreshToken));

        SecurityContextHolder.clearContext();
        String authChallenge2 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        String authResponse2 = buildAuthenticationJson(credIdB64, authChallenge2, origin, rpId, userHandle, keyPair);
        assertThrows(ResponseStatusException.class, () -> service.verifyAuthentication(authResponse2));
    }

    @Test
    void resolveRpId_handlesNullIpPortsAndConfiguredOverride() {
        assertEquals("org.friesoft.porturl", service.resolveRpId(null));
        assertEquals("org.friesoft.porturl", service.resolveRpId("  "));
        assertEquals("org.friesoft.porturl", service.resolveRpId("192.168.1.50"));
        assertEquals("org.friesoft.porturl", service.resolveRpId("[::1]"));
        assertEquals("portal.home.arpa", service.resolveRpId("portal.home.arpa:8443"));

        properties.getAuth().getRestoreCredentials().setRpId("custom.rp.example");
        assertEquals("custom.rp.example", service.resolveRpId("portal.home.arpa"));
    }

    @Test
    void disabledFeature_returnsNotFound() {
        properties.getAuth().getRestoreCredentials().setEnabled(false);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createAuthenticationOptions("portal.example.com"));
        assertEquals(404, ex.getStatusCode().value());
    }

    @Test
    void registrationEdgeCases_invalidPayloadWrongUserConflictAndMaxEviction() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);

        // Invalid registration JSON payloads
        assertThrows(ResponseStatusException.class, () -> service.verifyRegistration("not-json"));
        assertThrows(ResponseStatusException.class, () -> service.verifyRegistration("{\"response\":{}}"));
        String missingChalClientData = WebAuthnRestoreVerifier.encodeBase64Url("{\"type\":\"webauthn.create\"}".getBytes(StandardCharsets.UTF_8));
        String missingChalPayload = "{\"response\":{\"clientDataJSON\":\"" + missingChalClientData + "\"}}";
        assertThrows(ResponseStatusException.class, () -> service.verifyRegistration(missingChalPayload));

        // Unknown/expired challenge
        String validClientData = WebAuthnRestoreVerifier.encodeBase64Url("{\"challenge\":\"unknown\"}".getBytes(StandardCharsets.UTF_8));
        String unknownChalPayload = "{\"response\":{\"clientDataJSON\":\"" + validClientData + "\"}}";
        assertThrows(ResponseStatusException.class, () -> service.verifyRegistration(unknownChalPayload));

        // Challenge belongs to another user -> 403
        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String challengeForAlice = regOpts.get("challenge").asString();
        User bob = new User();
        bob.setId(99L);
        bob.setUsername("bob");
        when(userService.getOrProvisionCurrentUser()).thenReturn(bob);
        KeyPair kp = generateEcKeyPair();
        String regJsonForBob = buildRegistrationJson("c-bob".getBytes(StandardCharsets.UTF_8), challengeForAlice, "android:apk-key-hash:hash1", "portal.example.com", kp);
        ResponseStatusException forbiddenEx = assertThrows(ResponseStatusException.class, () -> service.verifyRegistration(regJsonForBob));
        assertEquals(403, forbiddenEx.getStatusCode().value());

        // Max credentials eviction (max = 1 -> second registration evicts first)
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        properties.getAuth().getRestoreCredentials().setMaxCredentialsPerUser(1);
        byte[] cred1 = "cred-one".getBytes(StandardCharsets.UTF_8);
        byte[] cred2 = "cred-two".getBytes(StandardCharsets.UTF_8);
        String c1 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        service.verifyRegistration(buildRegistrationJson(cred1, c1, "android:apk-key-hash:hash1", "portal.example.com", kp));
        // Make cred1 slightly older so eviction order is deterministic
        storedCreds.get(WebAuthnRestoreVerifier.encodeBase64Url(cred1)).setLastUsedAt(Instant.now().minusSeconds(60));

        String c2 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        service.verifyRegistration(buildRegistrationJson(cred2, c2, "android:apk-key-hash:hash1", "portal.example.com", kp));
        assertFalse(storedCreds.containsKey(WebAuthnRestoreVerifier.encodeBase64Url(cred1)));
        assertTrue(storedCreds.containsKey(WebAuthnRestoreVerifier.encodeBase64Url(cred2)));

        // Different user trying to register an already-taken credentialId -> 409
        when(userService.getOrProvisionCurrentUser()).thenReturn(bob);
        String cBob = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        String conflictJson = buildRegistrationJson(cred2, cBob, "android:apk-key-hash:hash1", "portal.example.com", kp);
        ResponseStatusException conflictEx = assertThrows(ResponseStatusException.class, () -> service.verifyRegistration(conflictJson));
        assertEquals(409, conflictEx.getStatusCode().value());
    }

    @Test
    void authenticationAndRefreshEdgeCases_missingTokensRpMismatchTransientKeycloakAndRevokeByTokenOnly() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.empty());

        // Bad assertion JSON -> 400
        assertThrows(ResponseStatusException.class, () -> service.verifyAuthentication("bad-json"));

        // Missing/unknown refresh tokens -> 401
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(null));
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession("  "));
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession("nonexistent-token"));

        // Register credential on portal.example.com
        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String regChallenge = regOpts.get("challenge").asString();
        String userHandle = regOpts.get("user").get("id").asString();
        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "edge-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:hashEdge";
        service.verifyRegistration(buildRegistrationJson(credBytes, regChallenge, origin, "portal.example.com", kp));

        // Unknown challenge -> 401
        String unknownChalAuth = buildAuthenticationJson(credIdB64, "missing-chal", origin, "portal.example.com", userHandle, kp);
        assertThrows(ResponseStatusException.class, () -> service.verifyAuthentication(unknownChalAuth));

        // rpId mismatch between challenge host and registered credential -> 401
        String otherRpChal = jsonMapper.readTree(service.createAuthenticationOptions("other.example.com").getOptionsJson()).get("challenge").asString();
        String wrongRpAuth = buildAuthenticationJson(credIdB64, otherRpChal, origin, "other.example.com", userHandle, kp);
        assertThrows(ResponseStatusException.class, () -> service.verifyAuthentication(wrongRpAuth));

        // Transient Keycloak status error fails closed with 503 without revoking the credential
        when(userResource.toRepresentation()).thenThrow(new RuntimeException("Keycloak temporarily unreachable"));
        String authChalFail = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        String transientAuthJson = buildAuthenticationJson(credIdB64, authChalFail, origin, "portal.example.com", userHandle, kp);
        ResponseStatusException transientEx = assertThrows(ResponseStatusException.class,
                () -> service.verifyAuthentication(transientAuthJson));
        assertEquals(503, transientEx.getStatusCode().value());
        assertFalse(storedCreds.get(credIdB64).isRevoked(), "Transient 503 must not revoke credential");

        // Once Keycloak recovers, authentication succeeds
        UserRepresentation recoveredRep = new UserRepresentation();
        recoveredRep.setId("kc-alice-123");
        recoveredRep.setEnabled(true);
        reset(userResource);
        when(userResource.toRepresentation()).thenReturn(recoveredRep);
        when(userResource.roles()).thenReturn(defaultRoleMapping);

        String authChal = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, authChal, origin, "portal.example.com", userHandle, kp));
        assertNotNull(session.getRefreshToken());

        // Transient Keycloak role-lookup error during refresh returns 503 WITHOUT consuming the refresh token
        when(userResource.roles()).thenThrow(new RuntimeException("Keycloak roles timeout"));
        String initialRefreshToken = session.getRefreshToken();
        ResponseStatusException roleOutageEx = assertThrows(ResponseStatusException.class,
                () -> service.refreshRestoredSession(initialRefreshToken));
        assertEquals(503, roleOutageEx.getStatusCode().value());
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // After role lookup recovers, the same refresh token still succeeds
        reset(userResource);
        when(userResource.toRepresentation()).thenReturn(recoveredRep);
        when(userResource.roles()).thenReturn(defaultRoleMapping);

        // Corrupt enrollment snapshot handled safely during refresh (yields empty authorities)
        storedCreds.get(credIdB64).setEnrollmentRolesSnapshot("not-valid-json");
        RestoredSessionResponse refreshed = service.refreshRestoredSession(initialRefreshToken);
        assertNotNull(refreshed.getAccessToken());

        // Unauthenticated revoke by refreshToken alone revokes both token and associated credential
        service.revoke(null, refreshed.getRefreshToken());
        assertTrue(storedCreds.get(credIdB64).isRevoked());

        // Refreshing when associated credential is revoked -> 401
        String revokedRefreshToken = refreshed.getRefreshToken();
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(revokedRefreshToken));
    }

    @Test
    void failsClosedWhenKeycloakAdminClientMissingAndFallsBackToAdminRealmWhenConfigured() throws Exception {
        properties.getKeycloak().setRealm("");
        properties.getKeycloak().getAdmin().setRealm("");
        RestoreCredentialService noKcService = new RestoreCredentialService(
                credentialRepository,
                sessionTokenRepository,
                userRepository,
                userService,
                verifier,
                sessionJwtService,
                cacheManager,
                properties,
                jsonMapper,
                null
        );

        User minimalUser = new User();
        minimalUser.setId(77L);
        minimalUser.setUsername("carol");
        when(userService.getOrProvisionCurrentUser()).thenReturn(minimalUser);

        JsonNode regOpts = jsonMapper.readTree(noKcService.createRegistrationOptions("portal.example.com").getOptionsJson());
        assertEquals("carol", regOpts.get("user").get("displayName").asString());
        String regChallenge = regOpts.get("challenge").asString();
        String userHandle = regOpts.get("user").get("id").asString();

        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "carol-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:carolHash";
        noKcService.verifyRegistration(buildRegistrationJson(credBytes, regChallenge, origin, "portal.example.com", kp));

        String authChal = jsonMapper.readTree(noKcService.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        String authJson = buildAuthenticationJson(credIdB64, authChal, origin, "portal.example.com", userHandle, kp);
        ResponseStatusException noKcEx = assertThrows(ResponseStatusException.class,
                () -> noKcService.verifyAuthentication(authJson));
        assertEquals(503, noKcEx.getStatusCode().value());
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // With keycloakAdminClient configured and only admin.realm set, restore succeeds via fallback realm
        properties.getKeycloak().setRealm("");
        properties.getKeycloak().getAdmin().setRealm("porturl-local");
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        JsonNode aliceReg = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        byte[] aliceCredBytes = "alice-admin-realm-cred".getBytes(StandardCharsets.UTF_8);
        String aliceCredB64 = WebAuthnRestoreVerifier.encodeBase64Url(aliceCredBytes);
        service.verifyRegistration(buildRegistrationJson(aliceCredBytes, aliceReg.get("challenge").asString(), origin, "portal.example.com", kp));

        String aliceChal = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse restored = service.verifyAuthentication(
                buildAuthenticationJson(aliceCredB64, aliceChal, origin, "portal.example.com", aliceReg.get("user").get("id").asString(), kp));
        assertNotNull(restored.getAccessToken());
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

        when(userResource.toRepresentation()).thenThrow(new NotFoundException("User not found"));

        String refreshToken = session.getRefreshToken();
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.refreshRestoredSession(refreshToken));
        assertEquals(401, ex.getStatusCode().value());
        assertTrue(storedCreds.get(credIdB64).isRevoked());
    }

    @Test
    void verifyAuthenticationAndRefresh_recomputesAuthoritiesFromKeycloakWithoutScopeExpansion() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "kc-alice-123",
                        "token",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_ADMIN"),
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("APP_GRAFANA_ACCESS"),
                                new SimpleGrantedAuthority("APP_docs-app_viewer")
                        )
                )
        );
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);

        JsonNode regOptions = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String regChallenge = regOptions.get("challenge").asString();
        String rpId = regOptions.get("rp").get("id").asString();
        String userHandle = regOptions.get("user").get("id").asString();

        KeyPair keyPair = generateEcKeyPair();
        byte[] credIdBytes = "roles-refresh-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credIdBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(credIdBytes, regChallenge, origin, rpId, keyPair));

        // Admin strips ROLE_ADMIN in Keycloak; Keycloak also has an internal role ("uma_authorization")
        // and another client's role ("other-client:secret") that were NOT emitted in the original PortUrl JWT.
        RoleMappingResource roleMapping = mock(RoleMappingResource.class);
        RoleScopeResource realmLevel = mock(RoleScopeResource.class);
        when(userResource.roles()).thenReturn(roleMapping);
        when(roleMapping.realmLevel()).thenReturn(realmLevel);

        RoleRepresentation userRole = new RoleRepresentation();
        userRole.setName("user");
        RoleRepresentation appRole = new RoleRepresentation();
        appRole.setName("APP_GRAFANA_ACCESS");
        RoleRepresentation internalRole = new RoleRepresentation();
        internalRole.setName("uma_authorization");
        when(realmLevel.listEffective()).thenReturn(List.of(userRole, appRole, internalRole));

        RoleRepresentation clientRole = new RoleRepresentation();
        clientRole.setName("viewer");
        ClientMappingsRepresentation clientMappings = new ClientMappingsRepresentation();
        clientMappings.setId("docs-app-uuid");
        clientMappings.setClient("docs-app");
        clientMappings.setMappings(List.of(clientRole));
        RoleScopeResource docsScope = mock(RoleScopeResource.class);
        when(roleMapping.clientLevel("docs-app-uuid")).thenReturn(docsScope);
        when(docsScope.listEffective()).thenReturn(List.of(clientRole));

        RoleRepresentation otherClientRole = new RoleRepresentation();
        otherClientRole.setName("secret");
        ClientMappingsRepresentation otherClientMappings = new ClientMappingsRepresentation();
        otherClientMappings.setId("other-client-uuid");
        otherClientMappings.setClient("other-client");
        otherClientMappings.setMappings(List.of(otherClientRole));
        RoleScopeResource otherScope = mock(RoleScopeResource.class);
        when(roleMapping.clientLevel("other-client-uuid")).thenReturn(otherScope);
        when(otherScope.listEffective()).thenReturn(List.of(otherClientRole));

        MappingsRepresentation mappings = new MappingsRepresentation();
        mappings.setRealmMappings(List.of(userRole));
        mappings.setClientMappings(Map.of("docs-app", clientMappings, "other-client", otherClientMappings));
        when(roleMapping.getAll()).thenReturn(mappings);

        SecurityContextHolder.clearContext();
        String authChallenge = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, authChallenge, origin, rpId, userHandle, keyPair));

        Jwt restoredJwt = sessionJwtService.getJwtDecoder().decode(session.getAccessToken());
        List<String> restoredAuths = restoredJwt.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES);
        assertFalse(restoredAuths.contains("ROLE_ADMIN"), "Revoked role must be stripped");
        assertFalse(restoredAuths.contains("ROLE_UMA_AUTHORIZATION"), "Out-of-scope realm role must not be added");
        assertFalse(restoredAuths.contains("APP_other-client_secret"), "Out-of-scope client role must not be added");
        assertEquals(List.of("ROLE_USER", "APP_GRAFANA_ACCESS", "APP_docs-app_viewer"), restoredAuths);

        // Further role revocation before refresh (user now has zero roles)
        when(realmLevel.listEffective()).thenReturn(List.of());
        MappingsRepresentation emptyMappings = new MappingsRepresentation();
        emptyMappings.setRealmMappings(List.of());
        emptyMappings.setClientMappings(Map.of());
        when(roleMapping.getAll()).thenReturn(emptyMappings);

        RestoredSessionResponse refreshed = service.refreshRestoredSession(session.getRefreshToken());
        Jwt refreshedJwt = sessionJwtService.getJwtDecoder().decode(refreshed.getAccessToken());
        assertEquals(List.of(), refreshedJwt.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES));
    }

    @Test
    void registration_rejectedWhenCallerUsesRestoredSessionJwt() {
        Jwt restoredJwt = Jwt.withTokenValue("restored-bearer")
                .header("alg", "ES256")
                .claim("iss", RestoreSessionJwtService.RESTORE_SESSION_ISSUER)
                .claim("sub", "kc-alice-123")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(restoredJwt, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        ResponseStatusException optsEx = assertThrows(ResponseStatusException.class,
                () -> service.createRegistrationOptions("portal.example.com"));
        assertEquals(403, optsEx.getStatusCode().value());

        ResponseStatusException verifyEx = assertThrows(ResponseStatusException.class,
                () -> service.verifyRegistration("{}"));
        assertEquals(403, verifyEx.getStatusCode().value());
    }

    @Test
    void refreshRestoredSession_concurrentRequestsWithSameTokenOnlyAllowOneRotation() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("kc-alice-123", "token", List.of()));
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);

        JsonNode regOptions = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String regChallenge = regOptions.get("challenge").asString();
        String rpId = regOptions.get("rp").get("id").asString();
        String userHandle = regOptions.get("user").get("id").asString();

        KeyPair keyPair = generateEcKeyPair();
        byte[] credIdBytes = "concurrent-refresh-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credIdBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(credIdBytes, regChallenge, origin, rpId, keyPair));

        SecurityContextHolder.clearContext();
        String authChallenge = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, authChallenge, origin, rpId, userHandle, keyPair));
        String sharedRefreshToken = session.getRefreshToken();

        // Barrier guarantees both concurrent requests pass initial validity checks before either consumes the token
        CyclicBarrier preConsumeBarrier = new CyclicBarrier(2);
        when(sessionTokenRepository.markRevokedIfActive(any(), any())).thenAnswer(inv -> {
            preConsumeBarrier.await(5, TimeUnit.SECONDS);
            Long id = inv.getArgument(0);
            Instant now = inv.getArgument(1);
            synchronized (storedTokens) {
                for (RestoreSessionToken t : storedTokens.values()) {
                    if (id != null && id.equals(t.getId()) && !t.isRevoked() && t.getExpiresAt().isAfter(now)) {
                        t.setRevoked(true);
                        return 1;
                    }
                }
                return 0;
            }
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger unauthorizedFailures = new AtomicInteger();

        Runnable task = () -> {
            ready.countDown();
            try {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                RestoredSessionResponse res = service.refreshRestoredSession(sharedRefreshToken);
                assertNotNull(res.getRefreshToken());
                successes.incrementAndGet();
            } catch (ResponseStatusException e) {
                if (e.getStatusCode().value() == 401) {
                    unauthorizedFailures.incrementAndGet();
                } else {
                    fail("Unexpected status: " + e.getStatusCode());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                fail("Interrupted");
            }
        };

        try {
            Future<?> f1 = pool.submit(task);
            Future<?> f2 = pool.submit(task);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            f1.get(5, TimeUnit.SECONDS);
            f2.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, successes.get(), "Exactly one concurrent refresh must succeed");
        assertEquals(1, unauthorizedFailures.get(), "The second concurrent refresh must be rejected with 401");
    }

    @Test
    void refreshRestoredSession_rejectsWhenAssociatedCredentialMissing() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        JsonNode regOptions = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String regChallenge = regOptions.get("challenge").asString();
        String rpId = regOptions.get("rp").get("id").asString();
        String userHandle = regOptions.get("user").get("id").asString();

        KeyPair keyPair = generateEcKeyPair();
        byte[] credIdBytes = "evicted-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credIdBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(credIdBytes, regChallenge, origin, rpId, keyPair));

        String authChallenge = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, authChallenge, origin, rpId, userHandle, keyPair));

        // Simulate credential being deleted/evicted from DB
        storedCreds.remove(credIdB64);

        String refreshToken = session.getRefreshToken();
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.refreshRestoredSession(refreshToken));
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void revoke_anonymousWithMatchingAndMismatchedCredentialIdAndSiblingTokens() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.empty());

        JsonNode reg1 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        KeyPair kp = generateEcKeyPair();
        byte[] cred1Bytes = "cred-match-1".getBytes(StandardCharsets.UTF_8);
        String cred1B64 = WebAuthnRestoreVerifier.encodeBase64Url(cred1Bytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(cred1Bytes, reg1.get("challenge").asString(), origin, "portal.example.com", kp));

        JsonNode reg2 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        byte[] cred2Bytes = "cred-other-2".getBytes(StandardCharsets.UTF_8);
        String cred2B64 = WebAuthnRestoreVerifier.encodeBase64Url(cred2Bytes);
        service.verifyRegistration(buildRegistrationJson(cred2Bytes, reg2.get("challenge").asString(), origin, "portal.example.com", kp));

        // Issue two sibling sessions for cred1
        String userHandle = reg1.get("user").get("id").asString();
        String cA = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse sessionA = service.verifyAuthentication(
                buildAuthenticationJson(cred1B64, cA, origin, "portal.example.com", userHandle, kp));
        String cB = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse sessionB = service.verifyAuthentication(
                buildAuthenticationJson(cred1B64, cB, origin, "portal.example.com", userHandle, kp));

        // Anonymous caller passing cred1's refresh token with cred2's credentialId -> 403 Forbidden
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> service.revoke(cred2B64, sessionA.getRefreshToken()));
        assertEquals(403, forbidden.getStatusCode().value());
        assertFalse(storedCreds.get(cred2B64).isRevoked());
        assertFalse(storedCreds.get(cred1B64).isRevoked());

        // Anonymous caller passing matching cred1Id + sessionA's refresh token -> revokes cred1 AND sibling sessionB
        String siblingToken = sessionB.getRefreshToken();
        String siblingHash = HexFormat.of().formatHex(WebAuthnRestoreVerifier.sha256(siblingToken.getBytes(StandardCharsets.UTF_8)));
        assertFalse(storedTokens.get(siblingHash).isRevoked());
        service.revoke(cred1B64, sessionA.getRefreshToken());
        assertTrue(storedCreds.get(cred1B64).isRevoked());
        assertTrue(storedTokens.get(siblingHash).isRevoked(), "Sibling refresh token must be immediately revoked in storage");
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(siblingToken));
    }

    @Test
    void verifyAuthenticationAndRefresh_rejectsAndRevokesWhenUserSubjectRebound() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        JsonNode regOptions = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String regChallenge = regOptions.get("challenge").asString();
        String rpId = regOptions.get("rp").get("id").asString();
        String userHandle = regOptions.get("user").get("id").asString();

        KeyPair kp = generateEcKeyPair();
        byte[] cred1Bytes = "rebind-auth-cred".getBytes(StandardCharsets.UTF_8);
        String cred1B64 = WebAuthnRestoreVerifier.encodeBase64Url(cred1Bytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(cred1Bytes, regChallenge, origin, rpId, kp));

        // Issue a refresh token before rebinding
        String c1 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(cred1B64, c1, origin, rpId, userHandle, kp));

        // Simulate local User row being rebound to a replacement Keycloak subject
        testUser.setProviderUserId("kc-replacement-999");

        // Refresh must fail with 401 and revoke the credential without querying Keycloak for replacement subject
        String refreshToken = session.getRefreshToken();
        ResponseStatusException refreshEx = assertThrows(ResponseStatusException.class,
                () -> service.refreshRestoredSession(refreshToken));
        assertEquals(401, refreshEx.getStatusCode().value());
        assertTrue(storedCreds.get(cred1B64).isRevoked());
        verify(usersResource, never()).get("kc-replacement-999");

        // Fresh credential whose user's subject is rebound before authentication must also be rejected & revoked
        testUser.setProviderUserId("kc-alice-123");
        JsonNode reg2 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        byte[] cred2Bytes = "rebind-auth-cred-2".getBytes(StandardCharsets.UTF_8);
        String cred2B64 = WebAuthnRestoreVerifier.encodeBase64Url(cred2Bytes);
        service.verifyRegistration(buildRegistrationJson(cred2Bytes, reg2.get("challenge").asString(), origin, rpId, kp));

        testUser.setProviderUserId("kc-replacement-999");
        String c2 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        String authJson2 = buildAuthenticationJson(cred2B64, c2, origin, rpId, reg2.get("user").get("id").asString(), kp);
        ResponseStatusException authEx = assertThrows(ResponseStatusException.class,
                () -> service.verifyAuthentication(authJson2));
        assertEquals(401, authEx.getStatusCode().value());
        assertTrue(storedCreds.get(cred2B64).isRevoked());
        verify(usersResource, never()).get("kc-replacement-999");
    }

    @Test
    void enrollmentAndOwnerRevoke_rejectOrIgnoreJwtSubjectMismatch() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.of(testUser));

        // Matching JWT subject succeeds for enrollment
        Jwt aliceJwt = Jwt.withTokenValue("kc-alice-token")
                .header("alg", "RS256")
                .claim("iss", "https://kc.example.com/realms/porturl-local")
                .claim("sub", "kc-alice-123")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(aliceJwt, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "subject-check-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        service.verifyRegistration(buildRegistrationJson(credBytes, regOpts.get("challenge").asString(), origin, "portal.example.com", kp));

        // Re-create a challenge under Alice, then switch SecurityContext to a JWT with a different subject
        // that still resolves to testUser (e.g., recycled username collision)
        String aliceChallenge = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson())
                .get("challenge").asString();
        Jwt mismatchedJwt = Jwt.withTokenValue("kc-impostor-token")
                .header("alg", "RS256")
                .claim("iss", "https://kc.example.com/realms/porturl-local")
                .claim("sub", "kc-impostor-999")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(mismatchedJwt, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        ResponseStatusException optsEx = assertThrows(ResponseStatusException.class,
                () -> service.createRegistrationOptions("portal.example.com"));
        assertEquals(403, optsEx.getStatusCode().value());

        String verifyJson = buildRegistrationJson("other-cred".getBytes(StandardCharsets.UTF_8), aliceChallenge, origin, "portal.example.com", kp);
        ResponseStatusException verifyEx = assertThrows(ResponseStatusException.class,
                () -> service.verifyRegistration(verifyJson));
        assertEquals(403, verifyEx.getStatusCode().value());

        // Mismatched subject cannot revoke Alice's credential via owner lookup
        service.revoke(credIdB64, null);
        assertFalse(storedCreds.get(credIdB64).isRevoked(), "Mismatched JWT subject must not revoke credential as owner");
    }

    @Test
    void resolveCurrentAuthorities_preservesCompositeInheritedClientRolesAndRestoresRegrantedRoles() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "kc-alice-123",
                        "token",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("APP_docs-app_viewer")
                        )
                )
        );
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);

        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "composite-client-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        String userHandle = regOpts.get("user").get("id").asString();
        service.verifyRegistration(buildRegistrationJson(credBytes, regOpts.get("challenge").asString(), origin, "portal.example.com", kp));

        // Direct clientMappings is empty because APP_docs-app_viewer is inherited via a realm composite role
        RoleMappingResource roleMapping = mock(RoleMappingResource.class);
        RoleScopeResource realmLevel = mock(RoleScopeResource.class);
        RoleScopeResource docsClientScope = mock(RoleScopeResource.class);
        ClientsResource clientsResource = mock(ClientsResource.class);
        when(userResource.roles()).thenReturn(roleMapping);
        when(roleMapping.realmLevel()).thenReturn(realmLevel);
        when(realmResource.clients()).thenReturn(clientsResource);

        ClientRepresentation docsClient = new ClientRepresentation();
        docsClient.setId("client-uuid-docs");
        docsClient.setClientId("docs-app");
        ClientRepresentation unrelatedClient = new ClientRepresentation();
        unrelatedClient.setId("client-uuid-other");
        unrelatedClient.setClientId("other-app");
        when(clientsResource.findAll()).thenReturn(List.of(docsClient, unrelatedClient));
        when(roleMapping.clientLevel("client-uuid-docs")).thenReturn(docsClientScope);

        RoleRepresentation userRole = new RoleRepresentation();
        userRole.setName("user");
        RoleRepresentation viewerRole = new RoleRepresentation();
        viewerRole.setName("viewer");
        when(realmLevel.listEffective()).thenReturn(List.of(userRole));
        when(docsClientScope.listEffective()).thenReturn(List.of(viewerRole));

        MappingsRepresentation mappings = new MappingsRepresentation();
        mappings.setRealmMappings(List.of(userRole));
        mappings.setClientMappings(Map.of());
        when(roleMapping.getAll()).thenReturn(mappings);

        SecurityContextHolder.clearContext();
        String c1 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, c1, origin, "portal.example.com", userHandle, kp));
        List<String> auths1 = sessionJwtService.getJwtDecoder().decode(session.getAccessToken())
                .getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES);
        assertEquals(List.of("ROLE_USER", "APP_docs-app_viewer"), auths1);
        verify(roleMapping, never()).clientLevel("client-uuid-other");

        // Temporarily revoke ROLE_USER -> stripped on refresh
        when(realmLevel.listEffective()).thenReturn(List.of());
        MappingsRepresentation noRealmMappings = new MappingsRepresentation();
        noRealmMappings.setRealmMappings(List.of());
        noRealmMappings.setClientMappings(Map.of());
        when(roleMapping.getAll()).thenReturn(noRealmMappings);
        RestoredSessionResponse refreshedStripped = service.refreshRestoredSession(session.getRefreshToken());
        List<String> auths2 = sessionJwtService.getJwtDecoder().decode(refreshedStripped.getAccessToken())
                .getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES);
        assertEquals(List.of("APP_docs-app_viewer"), auths2);

        // Re-grant ROLE_USER -> restored on next refresh because enrollmentRolesSnapshot is immutable
        when(realmLevel.listEffective()).thenReturn(List.of(userRole));
        when(roleMapping.getAll()).thenReturn(mappings);
        RestoredSessionResponse refreshedRestored = service.refreshRestoredSession(refreshedStripped.getRefreshToken());
        List<String> auths3 = sessionJwtService.getJwtDecoder().decode(refreshedRestored.getAccessToken())
                .getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES);
        assertEquals(List.of("ROLE_USER", "APP_docs-app_viewer"), auths3);
    }

    @Test
    void reEnrollmentAndReRegistrationAfterDeletion_assignFreshEnrollmentIdAndPreventOldTokenRevocation() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.empty());

        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "reenroll-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";

        // Enrollment 1
        JsonNode reg1 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        String userHandle = reg1.get("user").get("id").asString();
        service.verifyRegistration(buildRegistrationJson(credBytes, reg1.get("challenge").asString(), origin, "portal.example.com", kp));
        String enrollmentId1 = storedCreds.get(credIdB64).getEnrollmentId();
        assertNotNull(enrollmentId1);

        String c1 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse gen1Session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, c1, origin, "portal.example.com", userHandle, kp));

        // Same user re-enrolls same credentialId in-place -> new enrollmentId, old tokens revoked
        JsonNode reg2 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        service.verifyRegistration(buildRegistrationJson(credBytes, reg2.get("challenge").asString(), origin, "portal.example.com", kp));
        String enrollmentId2 = storedCreds.get(credIdB64).getEnrollmentId();
        assertNotEquals(enrollmentId1, enrollmentId2);
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // Enrollment 1 refresh token cannot refresh
        String gen1RefreshToken = gen1Session.getRefreshToken();
        assertThrows(ResponseStatusException.class, () -> service.refreshRestoredSession(gen1RefreshToken));

        // Authenticate under enrollment 2
        String c2 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse gen2Session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, c2, origin, "portal.example.com", userHandle, kp));

        // Anonymous revoke with old enrollment 1 token only -> must NOT revoke enrollment 2 credential or token
        service.revoke(null, gen1RefreshToken);
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // Anonymous revoke with explicit credentialId + old enrollment 1 token -> 403 Forbidden
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> service.revoke(credIdB64, gen1RefreshToken));
        assertEquals(403, forbidden.getStatusCode().value());
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // Simulate eviction/deletion of the credential row and subsequent fresh registration of the SAME credentialId
        storedCreds.remove(credIdB64);
        JsonNode reg3 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        service.verifyRegistration(buildRegistrationJson(credBytes, reg3.get("challenge").asString(), origin, "portal.example.com", kp));
        String enrollmentId3 = storedCreds.get(credIdB64).getEnrollmentId();
        assertNotEquals(enrollmentId1, enrollmentId3);
        assertNotEquals(enrollmentId2, enrollmentId3);

        // Neither enrollment 1 nor enrollment 2 refresh tokens can revoke the post-deletion replacement enrollment 3
        String gen2RefreshToken = gen2Session.getRefreshToken();
        ResponseStatusException forbiddenAfterDelete = assertThrows(ResponseStatusException.class,
                () -> service.revoke(credIdB64, gen2RefreshToken));
        assertEquals(403, forbiddenAfterDelete.getStatusCode().value());
        service.revoke(null, gen2RefreshToken);
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // Enrollment 3 authenticates and refreshes cleanly
        String c3 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse gen3Session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, c3, origin, "portal.example.com", userHandle, kp));
        assertNotNull(service.refreshRestoredSession(gen3Session.getRefreshToken()).getAccessToken());
    }

    @Test
    void resolveCurrentAuthorities_excludesDirectMappingsOmittedByEffectiveLookupAndReturns503OnClientNotFound() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "kc-alice-123",
                        "token",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_ADMIN"),
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("APP_docs-app_viewer")
                        )
                )
        );
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);

        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "effective-only-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        String userHandle = regOpts.get("user").get("id").asString();
        service.verifyRegistration(buildRegistrationJson(credBytes, regOpts.get("challenge").asString(), origin, "portal.example.com", kp));

        RoleMappingResource roleMapping = mock(RoleMappingResource.class);
        RoleScopeResource realmLevel = mock(RoleScopeResource.class);
        RoleScopeResource docsScope = mock(RoleScopeResource.class);
        when(userResource.roles()).thenReturn(roleMapping);
        when(roleMapping.realmLevel()).thenReturn(realmLevel);
        when(roleMapping.clientLevel("docs-uuid")).thenReturn(docsScope);

        // getAll() still includes stale direct grants (admin, viewer) that were removed before listEffective() ran
        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        RoleRepresentation userRole = new RoleRepresentation();
        userRole.setName("user");
        RoleRepresentation viewerRole = new RoleRepresentation();
        viewerRole.setName("viewer");

        ClientMappingsRepresentation docsMapping = new ClientMappingsRepresentation();
        docsMapping.setId("docs-uuid");
        docsMapping.setClient("docs-app");
        docsMapping.setMappings(List.of(viewerRole));

        MappingsRepresentation staleDirectMappings = new MappingsRepresentation();
        staleDirectMappings.setRealmMappings(List.of(adminRole, userRole));
        staleDirectMappings.setClientMappings(Map.of("docs-app", docsMapping));
        when(roleMapping.getAll()).thenReturn(staleDirectMappings);

        // Effective lookups omit admin and viewer
        when(realmLevel.listEffective()).thenReturn(List.of(userRole));
        when(docsScope.listEffective()).thenReturn(List.of());

        SecurityContextHolder.clearContext();
        String c1 = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse session = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, c1, origin, "portal.example.com", userHandle, kp));
        List<String> auths = sessionJwtService.getJwtDecoder().decode(session.getAccessToken())
                .getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES);
        assertEquals(List.of("ROLE_USER"), auths, "Stale direct mappings omitted by effective lookups must be excluded");

        // If the client UUID disappears mid-request (NotFoundException from clientLevel().listEffective()),
        // refresh must return 503 (not false 401 account-deleted) and leave refresh token unconsumed.
        when(docsScope.listEffective()).thenThrow(new NotFoundException("Client deleted"));
        String refreshToken = session.getRefreshToken();
        ResponseStatusException client404Ex = assertThrows(ResponseStatusException.class,
                () -> service.refreshRestoredSession(refreshToken));
        assertEquals(503, client404Ex.getStatusCode().value());
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // Subsequent retry once client mapping is cleared succeeds with the same refresh token
        MappingsRepresentation noClients = new MappingsRepresentation();
        noClients.setRealmMappings(List.of(userRole));
        noClients.setClientMappings(Map.of());
        when(roleMapping.getAll()).thenReturn(noClients);
        assertNotNull(service.refreshRestoredSession(refreshToken).getAccessToken());
    }

    @Test
    void verifyAuthentication_rechecksExpiryAfterKeycloakLookup() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "mid-lookup-expire-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        String userHandle = regOpts.get("user").get("id").asString();
        service.verifyRegistration(buildRegistrationJson(credBytes, regOpts.get("challenge").asString(), origin, "portal.example.com", kp));

        // Simulate credential expiring while Keycloak role lookup is in flight
        when(defaultRealmLevel.listEffective()).thenAnswer(_ -> {
            storedCreds.get(credIdB64).setExpiresAt(Instant.now().minusSeconds(1));
            return List.of();
        });

        String chal = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        String authJson = buildAuthenticationJson(credIdB64, chal, origin, "portal.example.com", userHandle, kp);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.verifyAuthentication(authJson));
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void revoke_spentRotatedRefreshTokenCannotRevokeActiveEnrollment() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.empty());

        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "spent-token-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        String userHandle = regOpts.get("user").get("id").asString();
        service.verifyRegistration(buildRegistrationJson(credBytes, regOpts.get("challenge").asString(), origin, "portal.example.com", kp));

        String chal = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse initial = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, chal, origin, "portal.example.com", userHandle, kp));
        String spentToken = initial.getRefreshToken();

        // Rotate refresh token so spentToken is now consumed/revoked
        RestoredSessionResponse rotated = service.refreshRestoredSession(spentToken);
        String liveToken = rotated.getRefreshToken();

        // Anonymous revoke with spentToken alone must NOT revoke the active credential or liveToken
        service.revoke(null, spentToken);
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // Anonymous revoke with explicit credentialId + spentToken -> 403 Forbidden
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> service.revoke(credIdB64, spentToken));
        assertEquals(403, forbidden.getStatusCode().value());
        assertFalse(storedCreds.get(credIdB64).isRevoked());

        // Current live refresh token still works
        assertNotNull(service.refreshRestoredSession(liveToken).getAccessToken());
    }

    @Test
    void yamlStorageMode_disablesRestoreCredentialsByDefaultUnlessExplicitlyEnabled() {
        properties.getAuth().getRestoreCredentials().setEnabled(null);
        properties.getStorage().setType(PorturlProperties.StorageType.YAML);
        assertFalse(properties.isRestoreCredentialsEnabled());

        ResponseStatusException disabled = assertThrows(ResponseStatusException.class,
                () -> service.createAuthenticationOptions("portal.example.com"));
        assertEquals(404, disabled.getStatusCode().value());

        properties.getAuth().getRestoreCredentials().setEnabled(true);
        assertTrue(properties.isRestoreCredentialsEnabled());
        assertNotNull(service.createAuthenticationOptions("portal.example.com").getOptionsJson());
    }

    @Test
    void revoke_overlappingRefreshConsumingTokenBeforeLockPreventsRevocation() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.empty());

        JsonNode regOpts = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        KeyPair kp = generateEcKeyPair();
        byte[] credBytes = "overlap-race-cred".getBytes(StandardCharsets.UTF_8);
        String credIdB64 = WebAuthnRestoreVerifier.encodeBase64Url(credBytes);
        String origin = "android:apk-key-hash:porturlReleaseHash123";
        String userHandle = regOpts.get("user").get("id").asString();
        service.verifyRegistration(buildRegistrationJson(credBytes, regOpts.get("challenge").asString(), origin, "portal.example.com", kp));

        String chal = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse initial = service.verifyAuthentication(
                buildAuthenticationJson(credIdB64, chal, origin, "portal.example.com", userHandle, kp));
        String racingToken = initial.getRefreshToken();

        // Simulate JPA L1 persistence-context staleness: findByTokenHash returns a detached/stale
        // snapshot with revoked=false, while an overlapping refresh consumes the DB row before the
        // credential lock is acquired (so markRevokedIfActive sees the updated DB state and returns 0).
        RestoreSessionToken realToken = storedTokens.values().stream()
                .filter(t -> t.getCredentialId().equals(credIdB64))
                .findFirst().orElseThrow();
        RestoreSessionToken staleCopy = new RestoreSessionToken();
        staleCopy.setId(realToken.getId());
        staleCopy.setUser(realToken.getUser());
        staleCopy.setCredentialId(realToken.getCredentialId());
        staleCopy.setEnrollmentId(realToken.getEnrollmentId());
        staleCopy.setTokenHash(realToken.getTokenHash());
        staleCopy.setRolesSnapshot(realToken.getRolesSnapshot());
        staleCopy.setCreatedAt(realToken.getCreatedAt());
        staleCopy.setExpiresAt(realToken.getExpiresAt());
        staleCopy.setRevoked(false);

        when(sessionTokenRepository.findByTokenHash(realToken.getTokenHash())).thenReturn(Optional.of(staleCopy));
        // Concurrent refresh consumes realToken in the DB right before revoke acquires the credential lock
        realToken.setRevoked(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.revoke(credIdB64, racingToken));
        assertEquals(403, ex.getStatusCode().value());
        assertFalse(storedCreds.get(credIdB64).isRevoked(),
                "Overlapping revoke with stale L1 token snapshot must not revoke active credential");
    }

    @Test
    void revoke_restoredSessionJwtCanOnlyRevokeOwnCredentialNotSiblingDevice() throws Exception {
        when(userService.getOrProvisionCurrentUser()).thenReturn(testUser);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.of(testUser));

        String origin = "android:apk-key-hash:porturlReleaseHash123";
        KeyPair kp1 = generateEcKeyPair();
        byte[] cred1Bytes = "device-1-cred".getBytes(StandardCharsets.UTF_8);
        String cred1Id = WebAuthnRestoreVerifier.encodeBase64Url(cred1Bytes);
        JsonNode reg1 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        service.verifyRegistration(buildRegistrationJson(cred1Bytes, reg1.get("challenge").asString(), origin, "portal.example.com", kp1));

        KeyPair kp2 = generateEcKeyPair();
        byte[] cred2Bytes = "device-2-cred".getBytes(StandardCharsets.UTF_8);
        String cred2Id = WebAuthnRestoreVerifier.encodeBase64Url(cred2Bytes);
        JsonNode reg2 = jsonMapper.readTree(service.createRegistrationOptions("portal.example.com").getOptionsJson());
        service.verifyRegistration(buildRegistrationJson(cred2Bytes, reg2.get("challenge").asString(), origin, "portal.example.com", kp2));

        // Authenticate device 1 and verify minted JWT contains its own credentialId claim
        String chal = jsonMapper.readTree(service.createAuthenticationOptions("portal.example.com").getOptionsJson()).get("challenge").asString();
        RestoredSessionResponse session1 = service.verifyAuthentication(
                buildAuthenticationJson(cred1Id, chal, origin, "portal.example.com", reg1.get("user").get("id").asString(), kp1));
        Jwt decoded1 = sessionJwtService.getJwtDecoder().decode(session1.getAccessToken());
        assertEquals(cred1Id, decoded1.getClaimAsString(RestoreSessionJwtService.CLAIM_CREDENTIAL_ID));

        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(decoded1, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        // Restored JWT from device 1 must NOT be allowed to revoke sibling device 2
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> service.revoke(cred2Id, null));
        assertEquals(403, forbidden.getStatusCode().value());
        assertFalse(storedCreds.get(cred2Id).isRevoked());

        // Restored JWT from device 1 CAN revoke its own device 1 credential
        service.revoke(cred1Id, null);
        assertTrue(storedCreds.get(cred1Id).isRevoked());
        assertFalse(storedCreds.get(cred2Id).isRevoked());
    }

    @Test
    void revoke_rejectsEmptyRequestWithBadRequest() {
        ResponseStatusException ex1 = assertThrows(ResponseStatusException.class,
                () -> service.revoke(null, null));
        assertEquals(400, ex1.getStatusCode().value());

        ResponseStatusException ex2 = assertThrows(ResponseStatusException.class,
                () -> service.revoke("   ", " "));
        assertEquals(400, ex2.getStatusCode().value());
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
        authData.put((byte) 0x01);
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
