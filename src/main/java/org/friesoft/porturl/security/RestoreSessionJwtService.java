package org.friesoft.porturl.security;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import lombok.extern.slf4j.Slf4j;
import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.entities.RestoreSigningKey;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.RestoreSigningKeyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Mints and validates PortUrl-signed ES256 JWT access tokens for sessions restored via
 * Android Credential Manager Restore Credentials.
 */
@Service
@Slf4j
public class RestoreSessionJwtService {

    public static final String RESTORE_SESSION_ISSUER = "porturl:restore-session";
    public static final String CLAIM_TOKEN_TYPE = "token_type";
    public static final String TOKEN_TYPE_RESTORE_SESSION = "restore_session";
    public static final String CLAIM_AUTHORITIES = "porturl_authorities";
    public static final String CLAIM_CREDENTIAL_ID = "porturl_restore_cid";

    private final RestoreSigningKeyRepository signingKeyRepository;
    private final PorturlProperties properties;
    @Nullable
    private final TransactionTemplate requiresNewTransactionTemplate;

    private final AtomicReference<ECKey> cachedSigningKey = new AtomicReference<>();
    private final AtomicReference<JwtDecoder> cachedJwtDecoder = new AtomicReference<>();

    @Autowired
    public RestoreSessionJwtService(
            RestoreSigningKeyRepository signingKeyRepository,
            PorturlProperties properties,
            @Nullable PlatformTransactionManager transactionManager
    ) {
        this.signingKeyRepository = signingKeyRepository;
        this.properties = properties;
        if (transactionManager != null) {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.requiresNewTransactionTemplate = template;
        } else {
            this.requiresNewTransactionTemplate = null;
        }
    }

    public RestoreSessionJwtService(
            RestoreSigningKeyRepository signingKeyRepository,
            PorturlProperties properties
    ) {
        this(signingKeyRepository, properties, null);
    }

    public String mintAccessToken(User user, List<String> authorities) {
        return mintAccessToken(user, authorities, null);
    }

    public String mintAccessToken(User user, List<String> authorities, @Nullable String credentialId) {
        try {
            ECKey signingKey = getOrCreateSigningKey();
            Instant now = Instant.now();
            long ttlSeconds = Math.max(60L, properties.getAuth().getRestoreCredentials().getAccessTokenTtlSeconds());
            Instant expiresAt = now.plusSeconds(ttlSeconds);

            String subject = (user.getProviderUserId() != null && !user.getProviderUserId().isBlank())
                    ? user.getProviderUserId()
                    : user.getUsername();

            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .issuer(RESTORE_SESSION_ISSUER)
                    .subject(subject)
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(expiresAt))
                    .claim(CLAIM_TOKEN_TYPE, TOKEN_TYPE_RESTORE_SESSION)
                    .claim("preferred_username", user.getUsername())
                    .claim(CLAIM_AUTHORITIES, authorities != null ? authorities : List.of());

            if (credentialId != null && !credentialId.isBlank()) {
                claims.claim(CLAIM_CREDENTIAL_ID, credentialId);
            }
            if (user.getEmail() != null) {
                claims.claim("email", user.getEmail());
            }
            if (user.getFirstName() != null) {
                claims.claim("given_name", user.getFirstName());
            }
            if (user.getLastName() != null) {
                claims.claim("family_name", user.getLastName());
            }

            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256)
                    .keyID(signingKey.getKeyID())
                    .type(JOSEObjectType.JWT)
                    .build();

            SignedJWT signedJWT = new SignedJWT(header, claims.build());
            signedJWT.sign(new ECDSASigner(signingKey));
            return signedJWT.serialize();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign restored session access token", e);
        }
    }

    public JwtDecoder getJwtDecoder() {
        JwtDecoder existing = cachedJwtDecoder.get();
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            existing = cachedJwtDecoder.get();
            if (existing != null) {
                return existing;
            }
            try {
                ECKey signingKey = getOrCreateSigningKey();
                DefaultJWTProcessor<SecurityContext> jwtProcessor = new DefaultJWTProcessor<>();
                jwtProcessor.setJWSKeySelector(new JWSVerificationKeySelector<>(
                        JWSAlgorithm.ES256,
                        new ImmutableJWKSet<>(new JWKSet(signingKey.toPublicJWK()))
                ));
                NimbusJwtDecoder decoder = new NimbusJwtDecoder(jwtProcessor);

                OAuth2TokenValidator<Jwt> tokenTypeValidator = jwt -> {
                    String tokenType = jwt.getClaimAsString(CLAIM_TOKEN_TYPE);
                    if (TOKEN_TYPE_RESTORE_SESSION.equals(tokenType)) {
                        return OAuth2TokenValidatorResult.success();
                    }
                    return OAuth2TokenValidatorResult.failure(
                            new OAuth2Error("invalid_token", "Unexpected token_type claim", null));
                };

                decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefaultWithIssuer(RESTORE_SESSION_ISSUER),
                        new JwtTimestampValidator(),
                        tokenTypeValidator
                ));
                cachedJwtDecoder.set(decoder);
                return decoder;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to initialize RestoreSessionJwtService decoder", e);
            }
        }
    }

    private ECKey getOrCreateSigningKey() {
        ECKey existing = cachedSigningKey.get();
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            existing = cachedSigningKey.get();
            if (existing != null) {
                return existing;
            }
            try {
                RestoreSigningKey stored = requiresNewTransactionTemplate != null
                        ? requiresNewTransactionTemplate.execute(_ -> loadOrCreateSigningKeyEntity())
                        : loadOrCreateSigningKeyEntity();
                if (stored == null) {
                    throw new IllegalStateException("Signing key transaction returned null");
                }
                ECKey parsed = ECKey.parse(stored.getJwkJson());
                cachedSigningKey.set(parsed);
                return parsed;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to load or create restore signing key", e);
            }
        }
    }

    private RestoreSigningKey loadOrCreateSigningKeyEntity() {
        return signingKeyRepository.findById(RestoreSigningKey.SINGLETON_ID)
                .orElseGet(this::generateAndPersistKey);
    }

    private RestoreSigningKey generateAndPersistKey() {
        try {
            String keyId = "porturl-restore-" + UUID.randomUUID().toString().substring(0, 8);
            ECKey generated = new ECKeyGenerator(Curve.P_256)
                    .keyID(keyId)
                    .generate();
            RestoreSigningKey entity = new RestoreSigningKey();
            entity.setId(RestoreSigningKey.SINGLETON_ID);
            entity.setKeyId(keyId);
            entity.setJwkJson(generated.toJSONString());
            entity.setCreatedAt(Instant.now());
            log.info("Generated new ES256 signing key {} for Restore Credentials sessions", keyId);
            return signingKeyRepository.save(entity);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate ES256 signing key", e);
        }
    }
}
