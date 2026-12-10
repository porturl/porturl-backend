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
import org.friesoft.porturl.security.RestoreSessionJwtService;
import org.friesoft.porturl.security.WebAuthnRestoreVerifier;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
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
        User user = userService.getOrProvisionCurrentUser();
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
        User user = userService.getOrProvisionCurrentUser();

        String challenge = extractChallenge(registrationResponseJson);
        Cache cache = requireChallengeCache();
        PendingRegistrationChallenge pending = cache.get(REG_PREFIX + challenge, PendingRegistrationChallenge.class);
        cache.evict(REG_PREFIX + challenge);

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

        // Periodic opportunistic cleanup of expired credentials
        credentialRepository.deleteByExpiresAtBefore(now);

        RestoreCredential entity = credentialRepository.findByCredentialId(verified.credentialId())
                .orElseGet(RestoreCredential::new);
        if (entity.getId() != null && !entity.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Credential ID already registered to another user");
        }

        entity.setUser(user);
        entity.setCredentialId(verified.credentialId());
        entity.setUserHandle(pending.userHandle());
        entity.setPublicKeySpki(verified.publicKeySpkiBase64Url());
        entity.setPublicKeyAlg(verified.publicKeyAlg());
        entity.setRpId(pending.rpId());
        entity.setOrigin(verified.origin());
        entity.setSignCount(verified.signCount());
        entity.setCredentialType(RestoreCredential.TYPE_RESTORE_KEY);
        entity.setRolesSnapshot(toJson(pending.authorities()));
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(now);
        }
        entity.setLastUsedAt(now);
        entity.setExpiresAt(expiresAt);
        entity.setRevoked(false);
        entity.setRevokedAt(null);

        credentialRepository.save(entity);
        enforceMaxCredentialsPerUser(user.getId());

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

        Cache cache = requireChallengeCache();
        PendingAuthenticationChallenge pending = cache.get(AUTH_PREFIX + header.challenge(), PendingAuthenticationChallenge.class);
        cache.evict(AUTH_PREFIX + header.challenge());
        if (pending == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired authentication challenge");
        }

        RestoreCredential credential = credentialRepository.findByCredentialId(header.credentialId())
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
        ensureUserEnabledInKeycloak(user, credential, null, now);

        credential.setSignCount(verified.newSignCount());
        credential.setLastUsedAt(now);
        credential.setExpiresAt(now.plus(Duration.ofDays(Math.max(1,
                properties.getAuth().getRestoreCredentials().getCredentialTtlDays()))));
        credentialRepository.save(credential);

        List<String> authorities = parseAuthoritiesSnapshot(credential.getRolesSnapshot());

        sessionTokenRepository.deleteByExpiresAtBefore(now);
        RestoredSessionResponse sessionResponse = issueRestoredSession(user, credential.getCredentialId(), authorities, now);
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

        RestoreCredential associatedCredential = null;
        if (existing.getCredentialId() != null) {
            Optional<RestoreCredential> credential = credentialRepository.findByCredentialId(existing.getCredentialId());
            if (credential.isPresent()) {
                associatedCredential = credential.get();
                if (associatedCredential.isRevoked() || !associatedCredential.getExpiresAt().isAfter(now)) {
                    existing.setRevoked(true);
                    sessionTokenRepository.save(existing);
                    throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Associated restore credential has been revoked");
                }
            }
        }

        User user = existing.getUser();
        ensureUserEnabledInKeycloak(user, associatedCredential, existing, now);

        // Rotate refresh token: revoke old token and issue a fresh one
        existing.setRevoked(true);
        sessionTokenRepository.save(existing);

        List<String> authorities = parseAuthoritiesSnapshot(existing.getRolesSnapshot());
        return issueRestoredSession(user, existing.getCredentialId(), authorities, now);
    }

    private void ensureUserEnabledInKeycloak(
            User user,
            @Nullable RestoreCredential credential,
            @Nullable RestoreSessionToken sessionToken,
            Instant now
    ) {
        if (keycloakAdminClient == null || user.getProviderUserId() == null || user.getProviderUserId().isBlank()) {
            return;
        }
        String realm = resolveKeycloakRealm();
        if (realm == null || realm.isBlank()) {
            return;
        }
        try {
            UserRepresentation representation = keycloakAdminClient.realm(realm)
                    .users()
                    .get(user.getProviderUserId())
                    .toRepresentation();
            if (representation == null || !Boolean.TRUE.equals(representation.isEnabled())) {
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
            // Do not break session restore/refresh on transient Keycloak admin API connectivity issues.
            log.warn("Could not verify user {} status in Keycloak; proceeding with stored credential", user.getUsername(), e);
        }
    }

    private void revokeCredentialAndSession(
            @Nullable RestoreCredential credential,
            @Nullable RestoreSessionToken sessionToken,
            Instant now
    ) {
        if (sessionToken != null) {
            sessionToken.setRevoked(true);
            sessionTokenRepository.save(sessionToken);
        }
        if (credential != null) {
            credential.setRevoked(true);
            credential.setRevokedAt(now);
            credentialRepository.save(credential);
            sessionTokenRepository.revokeByCredentialId(credential.getCredentialId());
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
        Instant now = Instant.now();
        Optional<User> currentUser = userService.findCurrentUserOptional();

        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String tokenHash = sha256Hex(rawRefreshToken);
            sessionTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
                token.setRevoked(true);
                sessionTokenRepository.save(token);
                if (token.getCredentialId() != null && (credentialId == null || credentialId.isBlank())) {
                    credentialRepository.findByCredentialId(token.getCredentialId()).ifPresent(cred -> {
                        cred.setRevoked(true);
                        cred.setRevokedAt(now);
                        credentialRepository.save(cred);
                    });
                }
            });
        }

        if (credentialId != null && !credentialId.isBlank() && currentUser.isPresent()) {
            credentialRepository.findByCredentialId(credentialId).ifPresent(cred -> {
                if (cred.getUser().getId().equals(currentUser.get().getId())) {
                    cred.setRevoked(true);
                    cred.setRevokedAt(now);
                    credentialRepository.save(cred);
                    sessionTokenRepository.revokeByCredentialId(credentialId);
                }
            });
        }
    }

    private RestoredSessionResponse issueRestoredSession(
            User user,
            String credentialId,
            List<String> authorities,
            Instant now
    ) {
        String accessToken = sessionJwtService.mintAccessToken(user, authorities);
        String rawRefreshToken = generateRandomBase64Url(32);

        RestoreSessionToken sessionToken = new RestoreSessionToken();
        sessionToken.setUser(user);
        sessionToken.setCredentialId(credentialId);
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

    private void enforceMaxCredentialsPerUser(Long userId) {
        int max = Math.max(1, properties.getAuth().getRestoreCredentials().getMaxCredentialsPerUser());
        List<RestoreCredential> active = credentialRepository.findByUserIdAndRevokedFalseOrderByLastUsedAtAsc(userId);
        if (active.size() > max) {
            int toDelete = active.size() - max;
            for (int i = 0; i < toDelete; i++) {
                RestoreCredential oldest = active.get(i);
                sessionTokenRepository.revokeByCredentialId(oldest.getCredentialId());
                credentialRepository.delete(oldest);
            }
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

    private void ensureEnabled() {
        if (!properties.getAuth().getRestoreCredentials().isEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Restore credentials are disabled");
        }
    }

    private String toJson(Object value) {
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize JSON", e);
        }
    }
}
