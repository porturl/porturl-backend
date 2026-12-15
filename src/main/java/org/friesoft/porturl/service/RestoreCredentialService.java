package org.friesoft.porturl.service;

import jakarta.ws.rs.NotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.dto.RestoreCredentialOptionsResponse;
import org.friesoft.porturl.dto.RestoreCredentialRegistrationResponse;
import org.friesoft.porturl.dto.RestoredSessionResponse;
import org.friesoft.porturl.entities.RestoreCredential;
import org.friesoft.porturl.entities.RestoreSessionToken;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.RestoreCredentialRepository;
import org.friesoft.porturl.repositories.RestoreSessionTokenRepository;
import org.friesoft.porturl.repositories.UserRepository;
import org.friesoft.porturl.security.RestoreSessionJwtService;
import org.friesoft.porturl.security.WebAuthnRestoreVerifier;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.ClientsResource;
import org.keycloak.admin.client.resource.RoleMappingResource;
import org.keycloak.admin.client.resource.RoleScopeResource;
import org.keycloak.representations.idm.ClientMappingsRepresentation;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.MappingsRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;

/**
 * WebAuthn Relying Party service for Android Credential Manager Restore Credentials.
 */
@Service
@Slf4j
public class RestoreCredentialService {

    private static final String CHALLENGE_CACHE = "restoreChallenges";
    private static final String REG_PREFIX = "reg:";
    private static final String AUTH_PREFIX = "auth:";
    private static final String DEFAULT_RP_ID = "org.friesoft.porturl";
    private static final String FIELD_CHALLENGE = "challenge";
    private static final String FIELD_CLIENT_DATA_JSON = "clientDataJSON";
    private static final Pattern IPV4_PATTERN = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

    private final SecureRandom secureRandom = new SecureRandom();

    private final RestoreCredentialRepository credentialRepository;
    private final RestoreSessionTokenRepository sessionTokenRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final WebAuthnRestoreVerifier webAuthnVerifier;
    private final RestoreSessionJwtService sessionJwtService;
    private final CacheManager cacheManager;
    private final PorturlProperties properties;
    private final JsonMapper jsonMapper;
    @Nullable
    private final Keycloak keycloakAdminClient;

    public RestoreCredentialService(
            RestoreCredentialRepository credentialRepository,
            RestoreSessionTokenRepository sessionTokenRepository,
            UserRepository userRepository,
            UserService userService,
            WebAuthnRestoreVerifier webAuthnVerifier,
            RestoreSessionJwtService sessionJwtService,
            CacheManager cacheManager,
            PorturlProperties properties,
            JsonMapper jsonMapper,
            @Nullable @Qualifier("keycloakAdmin") Keycloak keycloakAdminClient
    ) {
        this.credentialRepository = credentialRepository;
        this.sessionTokenRepository = sessionTokenRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.webAuthnVerifier = webAuthnVerifier;
        this.sessionJwtService = sessionJwtService;
        this.cacheManager = cacheManager;
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.keycloakAdminClient = keycloakAdminClient;
    }

    private record PendingRegistrationChallenge(
            Long userId,
            String userHandle,
            String rpId,
            List<String> authorities
    ) {
    }

    private record PendingAuthenticationChallenge(
            String rpId
    ) {
    }

    public RestoreCredentialOptionsResponse createRegistrationOptions(String requestHost) {
        ensureEnabled();
        ensureKeycloakAuthenticated();
        User user = userService.getOrProvisionCurrentUser();
        requireAuthenticatedSubjectMatches(user);
        List<String> authorities = extractCurrentAuthorities();

        String rpId = resolveRpId(requestHost);
        String rpName = resolveRpName();
        String challenge = generateRandomBase64Url(32);
        String userHandle = computeUserHandle(user);

        Cache cache = requireChallengeCache();
        cache.put(REG_PREFIX + challenge, new PendingRegistrationChallenge(
                user.getId(),
                userHandle,
                rpId,
                authorities
        ));

        Map<String, Object> rp = new LinkedHashMap<>();
        rp.put("name", rpName);
        rp.put("id", rpId);

        Map<String, Object> userMap = new LinkedHashMap<>();
        userMap.put("id", userHandle);
        userMap.put("name", user.getUsername());
        userMap.put("displayName", buildDisplayName(user));

        Map<String, Object> es256Param = new LinkedHashMap<>();
        es256Param.put("type", "public-key");
        es256Param.put("alg", WebAuthnRestoreVerifier.COSE_ALG_ES256);

        Map<String, Object> authenticatorSelection = new LinkedHashMap<>();
        authenticatorSelection.put("requireResidentKey", true);
        authenticatorSelection.put("residentKey", "required");
        authenticatorSelection.put("userVerification", "required");

        Map<String, Object> options = new LinkedHashMap<>();
        options.put(FIELD_CHALLENGE, challenge);
        options.put("rp", rp);
        options.put("user", userMap);
        options.put("pubKeyCredParams", List.of(es256Param));
        options.put("attestation", "none");
        options.put("excludeCredentials", List.of());
        options.put("authenticatorSelection", authenticatorSelection);

        RestoreCredentialOptionsResponse response = new RestoreCredentialOptionsResponse();
        response.setOptionsJson(toJson(options));
        return response;
    }

    @Transactional
    public RestoreCredentialRegistrationResponse verifyRegistration(String registrationResponseJson) {
        ensureEnabled();
        ensureKeycloakAuthenticated();
        User user = userService.getOrProvisionCurrentUser();
        requireAuthenticatedSubjectMatches(user);

        String challenge = extractChallenge(registrationResponseJson);
        PendingRegistrationChallenge pending = consumeChallenge(REG_PREFIX + challenge, PendingRegistrationChallenge.class);

        if (pending == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired registration challenge");
        }
        if (!pending.userId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Registration challenge does not belong to current user");
        }

        WebAuthnRestoreVerifier.VerifiedRegistration verified;
        try {
            verified = webAuthnVerifier.verifyRegistration(
                    registrationResponseJson,
                    challenge,
                    pending.rpId(),
                    properties.getAuth().getRestoreCredentials().getAllowedOrigins()
            );
        } catch (WebAuthnRestoreVerifier.VerificationException e) {
            log.warn("Restore credential registration verification failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        Instant now = Instant.now();
        Instant expiresAt = now.plus(Duration.ofDays(Math.max(1,
                properties.getAuth().getRestoreCredentials().getCredentialTtlDays())));

        // Lock the owning user row first to serialize concurrent registrations and cap enforcement.
        userRepository.findByIdForUpdate(user.getId());

        // Clean up expired credentials belonging only to this user so registrations for different
        // users never acquire cross-user credential locks.
        cleanupExpiredCredentialsForUser(user.getId(), now);

        RestoreCredential entity = credentialRepository.findByCredentialIdForUpdate(verified.credentialId())
                .orElseGet(RestoreCredential::new);
        if (entity.getId() != null) {
            if (!entity.getUser().getId().equals(user.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Credential ID already registered to another user");
            }
            sessionTokenRepository.revokeByCredentialId(verified.credentialId());
        }

        String enrollmentRolesJson = toJson(pending.authorities());
        entity.setUser(user);
        entity.setCredentialId(verified.credentialId());
        entity.setEnrollmentId(UUID.randomUUID().toString());
        entity.setUserHandle(pending.userHandle());
        entity.setPublicKeySpki(verified.publicKeySpkiBase64Url());
        entity.setPublicKeyAlg(verified.publicKeyAlg());
        entity.setRpId(pending.rpId());
        entity.setOrigin(verified.origin());
        entity.setSignCount(verified.signCount());
        entity.setCredentialType(RestoreCredential.TYPE_RESTORE_KEY);
        entity.setEnrollmentRolesSnapshot(enrollmentRolesJson);
        entity.setRolesSnapshot(enrollmentRolesJson);
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(now);
        }
        entity.setLastUsedAt(now);
        entity.setExpiresAt(expiresAt);
        entity.setRevoked(false);
        entity.setRevokedAt(null);

        credentialRepository.save(entity);
        enforceMaxCredentialsPerUser(user.getId(), verified.credentialId());

        log.info("Registered Restore Credential {} for user {}", verified.credentialId(), user.getUsername());
        RestoreCredentialRegistrationResponse response = new RestoreCredentialRegistrationResponse();
        response.setCredentialId(verified.credentialId());
        return response;
    }

    public RestoreCredentialOptionsResponse createAuthenticationOptions(String requestHost) {
        ensureEnabled();
        String rpId = resolveRpId(requestHost);
        String challenge = generateRandomBase64Url(32);

        Cache cache = requireChallengeCache();
        cache.put(AUTH_PREFIX + challenge, new PendingAuthenticationChallenge(rpId));

        Map<String, Object> options = new LinkedHashMap<>();
        options.put(FIELD_CHALLENGE, challenge);
        options.put("rpId", rpId);
        options.put("allowCredentials", List.of());
        options.put("userVerification", "discouraged");

        RestoreCredentialOptionsResponse response = new RestoreCredentialOptionsResponse();
        response.setOptionsJson(toJson(options));
        return response;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public RestoredSessionResponse verifyAuthentication(String authenticationResponseJson) {
        ensureEnabled();
        WebAuthnRestoreVerifier.ParsedAssertionHeader header;
        try {
            header = webAuthnVerifier.parseAssertionHeader(authenticationResponseJson);
        } catch (WebAuthnRestoreVerifier.VerificationException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        PendingAuthenticationChallenge pending = consumeChallenge(
                AUTH_PREFIX + header.challenge(), PendingAuthenticationChallenge.class);
        if (pending == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired authentication challenge");
        }

        RestoreCredential credential = credentialRepository.findByCredentialIdForUpdate(header.credentialId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown restore credential"));

        Instant now = Instant.now();
        if (credential.isRevoked() || !credential.getExpiresAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Restore credential is revoked or expired");
        }

        if (!credential.getRpId().equals(pending.rpId())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Relying party ID mismatch");
        }

        WebAuthnRestoreVerifier.VerifiedAuthentication verified;
        try {
            verified = webAuthnVerifier.verifyAuthentication(
                    authenticationResponseJson,
                    new WebAuthnRestoreVerifier.AuthenticationExpectation(
                            header.challenge(),
                            credential.getRpId(),
                            credential.getOrigin(),
                            credential.getUserHandle(),
                            credential.getPublicKeySpki(),
                            credential.getPublicKeyAlg(),
                            credential.getSignCount(),
                            properties.getAuth().getRestoreCredentials().getAllowedOrigins()
                    )
            );
        } catch (WebAuthnRestoreVerifier.VerificationException e) {
            log.warn("Restore credential authentication verification failed for cred {}: {}",
                    header.credentialId(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, e.getMessage());
        }

        User user = credential.getUser();
        ensureSubjectBindingMatches(user, credential, null, now);
        ensureUserEnabledInKeycloak(user, credential, null, now);

        List<String> authorities = resolveCurrentAuthorities(user, effectiveEnrollmentSnapshot(credential, null));

        // Recheck expiry after external Keycloak lookups so a credential that expired in-flight is not extended.
        Instant postLookupNow = Instant.now();
        if (credential.isRevoked() || !credential.getExpiresAt().isAfter(postLookupNow)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Restore credential is revoked or expired");
        }

        credential.setSignCount(verified.newSignCount());
        credential.setLastUsedAt(postLookupNow);
        credential.setExpiresAt(postLookupNow.plus(Duration.ofDays(Math.max(1,
                properties.getAuth().getRestoreCredentials().getCredentialTtlDays()))));
        credential.setRolesSnapshot(toJson(authorities));
        credentialRepository.save(credential);

        sessionTokenRepository.deleteByExpiresAtBefore(postLookupNow);
        RestoredSessionResponse sessionResponse = issueRestoredSession(
                user,
                credential.getCredentialId(),
                credential.getEnrollmentId(),
                authorities,
                postLookupNow
        );
        log.info("Restored session via Restore Credential {} for user {}", credential.getCredentialId(), user.getUsername());
        return sessionResponse;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public RestoredSessionResponse refreshRestoredSession(String rawRefreshToken) {
        ensureEnabled();
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing refresh token");
        }

        String tokenHash = sha256Hex(rawRefreshToken);
        RestoreSessionToken existing = sessionTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        Instant now = Instant.now();
        if (existing.isRevoked() || !existing.getExpiresAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is revoked or expired");
        }

        RestoreCredential associatedCredential = validateAssociatedCredential(existing, now);

        User user = existing.getUser();
        ensureSubjectBindingMatches(user, associatedCredential, existing, now);
        ensureUserEnabledInKeycloak(user, associatedCredential, existing, now);

        // Resolve live authorities before consuming the refresh token so transient Keycloak failures
        // return a retryable 503 without burning the caller's refresh token.
        List<String> authorities = resolveCurrentAuthorities(user, effectiveEnrollmentSnapshot(associatedCredential, existing));

        // Use a fresh timestamp at consumption time so a token or credential that expired during
        // Keycloak lookups cannot be rotated.
        Instant consumeNow = Instant.now();
        if (associatedCredential != null && !associatedCredential.getExpiresAt().isAfter(consumeNow)) {
            existing.setRevoked(true);
            sessionTokenRepository.save(existing);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Associated restore credential has expired");
        }

        // Atomically consume the refresh token so concurrent requests cannot rotate the same token twice
        int consumed = sessionTokenRepository.markRevokedIfActive(existing.getId(), consumeNow);
        if (consumed == 0) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token has already been used or revoked");
        }

        if (associatedCredential != null) {
            associatedCredential.setRolesSnapshot(toJson(authorities));
            credentialRepository.save(associatedCredential);
        }
        return issueRestoredSession(
                user,
                existing.getCredentialId(),
                existing.getEnrollmentId(),
                authorities,
                consumeNow
        );
    }

    private void ensureSubjectBindingMatches(
            User user,
            @Nullable RestoreCredential credential,
            @Nullable RestoreSessionToken sessionToken,
            Instant now
    ) {
        if (credential == null) {
            return;
        }
        String currentHandle = computeUserHandle(user);
        if (!currentHandle.equals(credential.getUserHandle())) {
            log.warn("Rejecting restore/refresh for credential {} due to subject binding mismatch on user {}",
                    credential.getCredentialId(), user.getUsername());
            revokeCredentialAndSession(credential, sessionToken, now);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Restore credential subject binding mismatch");
        }
    }

    @Nullable
    private RestoreCredential validateAssociatedCredential(RestoreSessionToken existing, Instant now) {
        if (existing.getCredentialId() == null) {
            return null;
        }
        Optional<RestoreCredential> credentialOpt = credentialRepository.findByCredentialIdForUpdate(existing.getCredentialId());
        if (credentialOpt.isEmpty()) {
            existing.setRevoked(true);
            sessionTokenRepository.save(existing);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Associated restore credential no longer exists");
        }
        RestoreCredential credential = credentialOpt.get();
        if (credential.isRevoked() || !credential.getExpiresAt().isAfter(now)) {
            existing.setRevoked(true);
            sessionTokenRepository.save(existing);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Associated restore credential has been revoked");
        }
        if (!Objects.equals(credential.getEnrollmentId(), existing.getEnrollmentId())) {
            existing.setRevoked(true);
            sessionTokenRepository.save(existing);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Associated restore credential has been superseded");
        }
        return credential;
    }

    private void ensureUserEnabledInKeycloak(
            User user,
            @Nullable RestoreCredential credential,
            @Nullable RestoreSessionToken sessionToken,
            Instant now
    ) {
        String realm = requireKeycloakAdminConfig(user);
        try {
            UserRepresentation representation = keycloakAdminClient.realm(realm)
                    .users()
                    .get(user.getProviderUserId())
                    .toRepresentation();
            if (representation == null) {
                log.warn("Keycloak returned empty user representation for {}; refusing restore/refresh without revoking",
                        user.getUsername());
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Unable to verify user status in Keycloak"
                );
            }
            if (!Boolean.TRUE.equals(representation.isEnabled())) {
                log.warn("Rejecting restore/refresh for disabled Keycloak user {}", user.getUsername());
                revokeCredentialAndSession(credential, sessionToken, now);
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User account is disabled");
            }
        } catch (NotFoundException _) {
            log.warn("Rejecting restore/refresh for deleted Keycloak user {}", user.getUsername());
            revokeCredentialAndSession(credential, sessionToken, now);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User account no longer exists");
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Could not verify user {} status in Keycloak; failing closed with 503", user.getUsername(), e);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to verify user status in Keycloak"
            );
        }
    }

    private List<String> resolveCurrentAuthorities(User user, @Nullable String enrollmentSnapshotJson) {
        List<String> enrollmentScope = parseAuthoritiesSnapshot(enrollmentSnapshotJson);
        String realm = requireKeycloakAdminConfig(user);
        try {
            RoleMappingResource roleMapping = keycloakAdminClient.realm(realm)
                    .users()
                    .get(user.getProviderUserId())
                    .roles();
            if (roleMapping == null) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Unable to resolve user roles from Keycloak"
                );
            }
            MappingsRepresentation allMappings = roleMapping.getAll();
            List<RoleRepresentation> effectiveRealmRoles = roleMapping.realmLevel() != null
                    ? roleMapping.realmLevel().listEffective()
                    : null;
            if (allMappings == null || effectiveRealmRoles == null) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Unable to resolve user roles from Keycloak"
                );
            }
            Set<String> activeInKeycloak = new LinkedHashSet<>();
            addNormalizedRealmRoles(activeInKeycloak, effectiveRealmRoles);
            Set<String> queriedClientUuids = new LinkedHashSet<>();
            addClientRoles(activeInKeycloak, allMappings.getClientMappings(), roleMapping, queriedClientUuids);
            addCompositeInheritedClientRoles(activeInKeycloak, enrollmentScope, realm, roleMapping, queriedClientUuids);

            // Intersect with the immutable enrollment JWT snapshot so revoked roles are stripped
            // immediately, temporarily removed roles can return if re-granted, and out-of-scope
            // Keycloak roles omitted by client mappers are never added.
            return enrollmentScope.stream()
                    .filter(activeInKeycloak::contains)
                    .distinct()
                    .toList();
        } catch (ResponseStatusException e) {
            throw e;
        } catch (NotFoundException _) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User account no longer exists");
        } catch (Exception e) {
            log.warn("Could not refresh authorities for user {} from Keycloak; failing closed with 503",
                    user.getUsername(), e);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to resolve user roles from Keycloak"
            );
        }
    }

    private String requireKeycloakAdminConfig(User user) {
        if (keycloakAdminClient == null || user.getProviderUserId() == null || user.getProviderUserId().isBlank()) {
            log.warn("Keycloak admin verification unavailable for user {}; failing closed with 503",
                    user.getUsername());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Keycloak admin verification is unavailable"
            );
        }
        String realm = resolveKeycloakRealm();
        if (realm == null || realm.isBlank()) {
            log.warn("Keycloak realm is not configured; failing closed with 503");
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Keycloak realm is not configured"
            );
        }
        return realm;
    }

    @Nullable
    private static String effectiveEnrollmentSnapshot(
            @Nullable RestoreCredential credential,
            @Nullable RestoreSessionToken sessionToken
    ) {
        if (credential != null && credential.getEnrollmentRolesSnapshot() != null) {
            return credential.getEnrollmentRolesSnapshot();
        }
        if (credential != null && credential.getRolesSnapshot() != null) {
            return credential.getRolesSnapshot();
        }
        return sessionToken != null ? sessionToken.getRolesSnapshot() : null;
    }

    private static void addNormalizedRealmRoles(Set<String> target, @Nullable List<RoleRepresentation> roles) {
        if (roles == null) {
            return;
        }
        for (RoleRepresentation role : roles) {
            if (role == null || role.getName() == null || role.getName().isBlank()) {
                continue;
            }
            String normalized = role.getName().toUpperCase(Locale.ROOT);
            if (!normalized.startsWith("ROLE_") && !normalized.startsWith("APP_")) {
                normalized = "ROLE_" + normalized;
            }
            target.add(normalized);
        }
    }

    private static void addClientRoles(
            Set<String> target,
            @Nullable Map<String, ClientMappingsRepresentation> clientMappings,
            RoleMappingResource roleMapping,
            Set<String> queriedClientUuids
    ) {
        if (clientMappings == null) {
            return;
        }
        for (Map.Entry<String, ClientMappingsRepresentation> entry : clientMappings.entrySet()) {
            ClientMappingsRepresentation clientMapping = entry.getValue();
            if (clientMapping == null) {
                continue;
            }
            String clientId = (clientMapping.getClient() != null && !clientMapping.getClient().isBlank())
                    ? clientMapping.getClient()
                    : entry.getKey();
            if (clientMapping.getId() != null && !clientMapping.getId().isBlank()) {
                queriedClientUuids.add(clientMapping.getId());
                addClientRoleList(target, clientId, fetchEffectiveClientRoles(roleMapping, clientMapping.getId()));
            }
        }
    }

    private void addCompositeInheritedClientRoles(
            Set<String> target,
            List<String> enrollmentScope,
            String realm,
            RoleMappingResource roleMapping,
            Set<String> queriedClientUuids
    ) {
        List<String> unresolvedAppRoles = enrollmentScope.stream()
                .filter(authority -> authority.startsWith("APP_") && !target.contains(authority))
                .toList();
        if (unresolvedAppRoles.isEmpty()) {
            return;
        }
        ClientsResource clientsResource = keycloakAdminClient.realm(realm).clients();
        if (clientsResource == null) {
            return;
        }
        List<ClientRepresentation> clients = clientsResource.findAll();
        if (clients == null) {
            return;
        }
        for (ClientRepresentation client : clients) {
            if (client == null
                    || client.getId() == null
                    || client.getId().isBlank()
                    || client.getClientId() == null
                    || client.getClientId().isBlank()
                    || !queriedClientUuids.add(client.getId())) {
                continue;
            }
            String prefix = "APP_" + client.getClientId() + "_";
            boolean relevant = unresolvedAppRoles.stream().anyMatch(authority -> authority.startsWith(prefix));
            if (!relevant) {
                continue;
            }
            addClientRoleList(target, client.getClientId(), fetchEffectiveClientRoles(roleMapping, client.getId()));
        }
    }

    @Nullable
    private static List<RoleRepresentation> fetchEffectiveClientRoles(
            RoleMappingResource roleMapping,
            String clientUuid
    ) {
        try {
            RoleScopeResource clientScope = roleMapping.clientLevel(clientUuid);
            return clientScope != null ? clientScope.listEffective() : null;
        } catch (NotFoundException _) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to resolve client roles from Keycloak"
            );
        }
    }

    private static void addClientRoleList(
            Set<String> target,
            String clientId,
            @Nullable List<RoleRepresentation> roles
    ) {
        if (roles == null || clientId == null || clientId.isBlank()) {
            return;
        }
        for (RoleRepresentation role : roles) {
            if (role != null && role.getName() != null && !role.getName().isBlank()) {
                target.add("APP_" + clientId + "_" + role.getName());
            }
        }
    }

    private void revokeCredentialAndSession(
            @Nullable RestoreCredential credential,
            @Nullable RestoreSessionToken sessionToken,
            Instant now
    ) {
        if (credential != null) {
            credential.setRevoked(true);
            credential.setRevokedAt(now);
            credentialRepository.save(credential);
            sessionTokenRepository.revokeByCredentialId(credential.getCredentialId());
        }
        if (sessionToken != null) {
            sessionToken.setRevoked(true);
            sessionTokenRepository.save(sessionToken);
        }
    }

    private String resolveKeycloakRealm() {
        if (properties.getKeycloak().getRealm() != null && !properties.getKeycloak().getRealm().isBlank()) {
            return properties.getKeycloak().getRealm();
        }
        return properties.getKeycloak().getAdmin().getRealm();
    }

    @Transactional
    public void revoke(String credentialId, String rawRefreshToken) {
        ensureEnabled();
        String requestedCredentialId = (credentialId != null && !credentialId.isBlank()) ? credentialId.trim() : null;
        String normalizedRefreshToken = (rawRefreshToken != null && !rawRefreshToken.isBlank()) ? rawRefreshToken.trim() : null;
        if (requestedCredentialId == null && normalizedRefreshToken == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least one of credentialId or refreshToken must be provided"
            );
        }

        Instant now = Instant.now();
        Optional<User> currentUser = findSubjectVerifiedCurrentUser();
        boolean callerIsRestoredSession = isRestoreSessionJwtAuthenticated();
        String callerScopedCredentialId = callerIsRestoredSession ? getRestoreSessionCredentialIdClaim() : null;
        if (callerIsRestoredSession
                && requestedCredentialId != null
                && !requestedCredentialId.equals(callerScopedCredentialId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Restored session bearer token is only authorized to revoke its own restore credential"
            );
        }
        boolean credentialRevokedViaToken = false;

        if (normalizedRefreshToken != null) {
            String tokenHash = sha256Hex(normalizedRefreshToken);
            Optional<RestoreSessionToken> tokenOpt = sessionTokenRepository.findByTokenHash(tokenHash);
            if (tokenOpt.isPresent()) {
                credentialRevokedViaToken = revokeUsingRefreshToken(
                        tokenOpt.get(),
                        requestedCredentialId,
                        currentUser,
                        callerIsRestoredSession,
                        callerScopedCredentialId,
                        now
                );
            }
        }

        if (requestedCredentialId != null && !credentialRevokedViaToken && currentUser.isPresent()) {
            if (!callerIsRestoredSession || requestedCredentialId.equals(callerScopedCredentialId)) {
                revokeOwnedCredential(requestedCredentialId, currentUser.get(), now);
            }
        }
    }

    private boolean revokeUsingRefreshToken(
            RestoreSessionToken token,
            @Nullable String requestedCredentialId,
            Optional<User> currentUser,
            boolean callerIsRestoredSession,
            @Nullable String callerScopedCredentialId,
            Instant now
    ) {
        if (requestedCredentialId != null
                && !requestedCredentialId.equals(token.getCredentialId())
                && !isAuthorizedOwnerForCredential(
                        requestedCredentialId, currentUser, callerIsRestoredSession, callerScopedCredentialId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Refresh token is not authorized to revoke the requested credential"
            );
        }
        if (token.getCredentialId() != null
                && (requestedCredentialId == null || requestedCredentialId.equals(token.getCredentialId()))) {
            return revokeMatchingCredentialForToken(
                    token, requestedCredentialId, currentUser, callerIsRestoredSession, callerScopedCredentialId, now);
        }
        sessionTokenRepository.markRevokedIfActive(token.getId(), now);
        return false;
    }

    private boolean revokeMatchingCredentialForToken(
            RestoreSessionToken token,
            @Nullable String requestedCredentialId,
            Optional<User> currentUser,
            boolean callerIsRestoredSession,
            @Nullable String callerScopedCredentialId,
            Instant now
    ) {
        Optional<RestoreCredential> credOpt = credentialRepository.findByCredentialIdForUpdate(token.getCredentialId());
        if (credOpt.isPresent()) {
            RestoreCredential cred = credOpt.get();
            boolean authorizedOwner = currentUser.isPresent()
                    && cred.getUser().getId().equals(currentUser.get().getId())
                    && (!callerIsRestoredSession || cred.getCredentialId().equals(callerScopedCredentialId));
            if (!Objects.equals(cred.getEnrollmentId(), token.getEnrollmentId())) {
                if (requestedCredentialId != null && !authorizedOwner) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Refresh token is not authorized to revoke a superseded credential enrollment"
                    );
                }
                token.setRevoked(true);
                sessionTokenRepository.save(token);
                sessionTokenRepository.revokeByCredentialIdAndEnrollmentId(
                        token.getCredentialId(), token.getEnrollmentId());
                return false;
            }
            if (!cred.isRevoked()) {
                // Re-verify token liveness directly in the database under the credential lock
                // (bypassing the JPA L1 persistence-context copy) so a token already consumed by
                // an overlapping refresh cannot revoke the active enrollment and its successor.
                int markedActive = sessionTokenRepository.markRevokedIfActive(token.getId(), now);
                if (markedActive == 0) {
                    if (requestedCredentialId != null && !authorizedOwner) {
                        throw new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Revoked or expired refresh token cannot revoke an active restore credential"
                        );
                    }
                    return false;
                }
                token.setRevoked(true);
                cred.setRevoked(true);
                cred.setRevokedAt(now);
                credentialRepository.save(cred);
                sessionTokenRepository.revokeByCredentialIdAndEnrollmentId(
                        token.getCredentialId(), token.getEnrollmentId());
                return true;
            }
        } else {
            int markedActive = sessionTokenRepository.markRevokedIfActive(token.getId(), now);
            if (markedActive == 0) {
                return false;
            }
            token.setRevoked(true);
            sessionTokenRepository.revokeByCredentialIdAndEnrollmentId(
                    token.getCredentialId(), token.getEnrollmentId());
            return true;
        }
        token.setRevoked(true);
        sessionTokenRepository.save(token);
        sessionTokenRepository.revokeByCredentialIdAndEnrollmentId(
                token.getCredentialId(), token.getEnrollmentId());
        return true;
    }

    private void revokeOwnedCredential(String credentialId, User currentUser, Instant now) {
        credentialRepository.findByCredentialIdForUpdate(credentialId).ifPresent(cred -> {
            if (cred.getUser().getId().equals(currentUser.getId())) {
                cred.setRevoked(true);
                cred.setRevokedAt(now);
                credentialRepository.save(cred);
                sessionTokenRepository.revokeByCredentialId(credentialId);
            }
        });
    }

    private boolean isAuthorizedOwnerForCredential(
            String credentialId,
            Optional<User> currentUser,
            boolean callerIsRestoredSession,
            @Nullable String callerScopedCredentialId
    ) {
        if (currentUser.isEmpty()) {
            return false;
        }
        if (callerIsRestoredSession && !credentialId.equals(callerScopedCredentialId)) {
            return false;
        }
        return credentialRepository.findByCredentialId(credentialId)
                .map(cred -> cred.getUser().getId().equals(currentUser.get().getId()))
                .orElse(false);
    }

    private RestoredSessionResponse issueRestoredSession(
            User user,
            String credentialId,
            String enrollmentId,
            List<String> authorities,
            Instant now
    ) {
        String accessToken = sessionJwtService.mintAccessToken(user, authorities, credentialId);
        String rawRefreshToken = generateRandomBase64Url(32);

        RestoreSessionToken sessionToken = new RestoreSessionToken();
        sessionToken.setUser(user);
        sessionToken.setCredentialId(credentialId);
        sessionToken.setEnrollmentId(enrollmentId != null ? enrollmentId : "");
        sessionToken.setTokenHash(sha256Hex(rawRefreshToken));
        sessionToken.setRolesSnapshot(toJson(authorities));
        sessionToken.setCreatedAt(now);
        sessionToken.setExpiresAt(now.plus(Duration.ofDays(Math.max(1,
                properties.getAuth().getRestoreCredentials().getRefreshTokenTtlDays()))));
        sessionToken.setRevoked(false);
        sessionTokenRepository.save(sessionToken);

        RestoredSessionResponse response = new RestoredSessionResponse();
        response.setAccessToken(accessToken);
        response.setRefreshToken(rawRefreshToken);
        response.setTokenType("Bearer");
        response.setExpiresIn(Math.max(60L, properties.getAuth().getRestoreCredentials().getAccessTokenTtlSeconds()));
        response.setCredentialId(credentialId);
        return response;
    }

    private void cleanupExpiredCredentialsForUser(Long userId, Instant cutoff) {
        List<String> expiredIds = credentialRepository.findCredentialIdsByUserIdAndExpiresAtBefore(userId, cutoff);
        if (expiredIds == null || expiredIds.isEmpty()) {
            return;
        }
        List<String> sortedIds = expiredIds.stream().sorted().toList();
        for (String expiredId : sortedIds) {
            credentialRepository.findByCredentialIdForUpdate(expiredId).ifPresent(locked -> {
                if (locked.getUser().getId().equals(userId) && !locked.getExpiresAt().isAfter(Instant.now())) {
                    sessionTokenRepository.revokeByCredentialIdAndEnrollmentId(
                            locked.getCredentialId(), locked.getEnrollmentId());
                    credentialRepository.delete(locked);
                }
            });
        }
    }

    private void enforceMaxCredentialsPerUser(Long userId, String keepCredentialId) {
        int max = Math.max(1, properties.getAuth().getRestoreCredentials().getMaxCredentialsPerUser());
        // Lock all active credentials for this user in deterministic credentialId order so concurrent
        // assertions cannot update lastUsedAt mid-eviction and another user's replacement credential
        // can never be matched or deleted.
        List<RestoreCredential> lockedActive = credentialRepository.findActiveByUserIdForUpdateOrderByCredentialIdAsc(userId);
        if (lockedActive.size() <= max) {
            return;
        }
        List<RestoreCredential> lruOrder = lockedActive.stream()
                .filter(cred -> cred.getUser().getId().equals(userId) && !cred.isRevoked())
                .sorted(java.util.Comparator.comparing(RestoreCredential::getLastUsedAt)
                        .thenComparing(RestoreCredential::getCredentialId))
                .toList();
        int remainingToEvict = lruOrder.size() - max;
        for (RestoreCredential candidate : lruOrder) {
            if (remainingToEvict <= 0) {
                break;
            }
            if (keepCredentialId.equals(candidate.getCredentialId())) {
                continue;
            }
            sessionTokenRepository.revokeByCredentialIdAndEnrollmentId(
                    candidate.getCredentialId(), candidate.getEnrollmentId());
            credentialRepository.delete(candidate);
            remainingToEvict--;
        }
    }

    private String extractChallenge(String registrationResponseJson) {
        try {
            JsonNode root = jsonMapper.readTree(registrationResponseJson);
            JsonNode response = root.get("response");
            if (response == null || !response.hasNonNull(FIELD_CLIENT_DATA_JSON)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing clientDataJSON");
            }
            byte[] clientDataBytes = WebAuthnRestoreVerifier.decodeBase64Url(
                    response.get(FIELD_CLIENT_DATA_JSON).asString(), FIELD_CLIENT_DATA_JSON);
            JsonNode clientData = jsonMapper.readTree(new String(clientDataBytes, StandardCharsets.UTF_8));
            if (!clientData.hasNonNull(FIELD_CHALLENGE)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing challenge in clientDataJSON");
            }
            return clientData.get(FIELD_CHALLENGE).asString();
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception _) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid registrationResponseJson");
        }
    }

    private List<String> extractCurrentAuthorities() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return List.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a != null && !a.isBlank())
                .distinct()
                .toList();
    }

    private List<String> parseAuthoritiesSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            log.warn("Failed to parse rolesSnapshot, defaulting to empty authorities", e);
            return List.of();
        }
    }

    public String resolveRpId(String requestHost) {
        String configured = properties.getAuth().getRestoreCredentials().getRpId();
        if (configured != null && !configured.isBlank()) {
            return configured.trim().toLowerCase(Locale.ROOT);
        }
        if (requestHost == null || requestHost.isBlank()) {
            return DEFAULT_RP_ID;
        }
        String host = requestHost.trim().toLowerCase(Locale.ROOT);
        int colonIdx = host.indexOf(':');
        if (colonIdx > 0 && !host.startsWith("[")) {
            host = host.substring(0, colonIdx);
        }
        if (host.isBlank() || host.startsWith("[") || host.contains(":") || IPV4_PATTERN.matcher(host).matches()) {
            return DEFAULT_RP_ID;
        }
        return host;
    }

    private String resolveRpName() {
        String configured = properties.getAuth().getRestoreCredentials().getRpName();
        return (configured != null && !configured.isBlank()) ? configured.trim() : "PortUrl";
    }

    private String computeUserHandle(User user) {
        String stableId = (user.getProviderUserId() != null && !user.getProviderUserId().isBlank())
                ? user.getProviderUserId()
                : String.valueOf(user.getId());
        return WebAuthnRestoreVerifier.encodeBase64Url(
                WebAuthnRestoreVerifier.sha256(stableId.getBytes(StandardCharsets.UTF_8)));
    }

    private String buildDisplayName(User user) {
        List<String> parts = new ArrayList<>();
        if (user.getFirstName() != null && !user.getFirstName().isBlank()) {
            parts.add(user.getFirstName().trim());
        }
        if (user.getLastName() != null && !user.getLastName().isBlank()) {
            parts.add(user.getLastName().trim());
        }
        return parts.isEmpty() ? user.getUsername() : String.join(" ", parts);
    }

    private String generateRandomBase64Url(int byteLength) {
        byte[] bytes = new byte[byteLength];
        secureRandom.nextBytes(bytes);
        return WebAuthnRestoreVerifier.encodeBase64Url(bytes);
    }

    private static String sha256Hex(String value) {
        return HexFormat.of().formatHex(WebAuthnRestoreVerifier.sha256(value.getBytes(StandardCharsets.UTF_8)));
    }

    private Cache requireChallengeCache() {
        Cache cache = cacheManager.getCache(CHALLENGE_CACHE);
        if (cache == null) {
            throw new IllegalStateException("Cache '" + CHALLENGE_CACHE + "' is not configured");
        }
        return cache;
    }

    @Nullable
    private <T> T consumeChallenge(String key, Class<T> type) {
        Cache cache = requireChallengeCache();
        Object nativeCache = cache.getNativeCache();
        Object raw;
        if (nativeCache instanceof com.github.benmanes.caffeine.cache.Cache<?, ?> caffeineCache) {
            raw = caffeineCache.asMap().remove(key);
        } else if (nativeCache instanceof ConcurrentMap<?, ?> map) {
            raw = map.remove(key);
        } else {
            synchronized (cache) {
                raw = cache.get(key, type);
                cache.evict(key);
            }
        }
        return type.isInstance(raw) ? type.cast(raw) : null;
    }

    private void ensureEnabled() {
        if (!properties.isRestoreCredentialsEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Restore credentials are disabled");
        }
    }

    private void ensureKeycloakAuthenticated() {
        if (isRestoreSessionJwtAuthenticated()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Restored sessions cannot enroll new restore credentials; sign in with Keycloak"
            );
        }
    }

    private boolean isRestoreSessionJwtAuthenticated() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication instanceof JwtAuthenticationToken jwtAuth
                && RestoreSessionJwtService.RESTORE_SESSION_ISSUER.equals(
                        jwtAuth.getToken().getClaimAsString("iss"));
    }

    @Nullable
    private String getRestoreSessionCredentialIdClaim() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth
                && RestoreSessionJwtService.RESTORE_SESSION_ISSUER.equals(
                        jwtAuth.getToken().getClaimAsString("iss"))) {
            String cid = jwtAuth.getToken().getClaimAsString(RestoreSessionJwtService.CLAIM_CREDENTIAL_ID);
            return (cid != null && !cid.isBlank()) ? cid : null;
        }
        return null;
    }

    private void requireAuthenticatedSubjectMatches(User user) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            String subject = jwtAuth.getToken().getSubject();
            String providerUserId = user.getProviderUserId();
            if (subject == null || subject.isBlank() || providerUserId == null || !subject.equals(providerUserId)) {
                log.warn("Rejecting restore credential enrollment for user {} due to JWT subject mismatch",
                        user.getUsername());
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Authenticated subject does not match user account"
                );
            }
        }
    }

    private Optional<User> findSubjectVerifiedCurrentUser() {
        Optional<User> currentUser = userService.findCurrentUserOptional();
        if (currentUser.isEmpty()) {
            return Optional.empty();
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            String subject = jwtAuth.getToken().getSubject();
            String providerUserId = currentUser.get().getProviderUserId();
            if (subject == null || subject.isBlank() || providerUserId == null || !subject.equals(providerUserId)) {
                log.warn("Ignoring owner revocation privilege for user {} due to JWT subject mismatch",
                        currentUser.get().getUsername());
                return Optional.empty();
            }
        }
        return currentUser;
    }

    private String toJson(Object value) {
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize JSON", e);
        }
    }
}
