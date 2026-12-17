package org.friesoft.porturl.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.entities.RestoreSigningKey;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.RestoreSigningKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RestoreSessionJwtServiceTest {

    @Mock
    private RestoreSigningKeyRepository signingKeyRepository;

    private final AtomicReference<RestoreSigningKey> persistedKey = new AtomicReference<>();
    private RestoreSessionJwtService service;

    @BeforeEach
    void setUp() {
        PorturlProperties properties = new PorturlProperties();
        service = new RestoreSessionJwtService(signingKeyRepository, properties);

        lenient().when(signingKeyRepository.findById(RestoreSigningKey.SINGLETON_ID))
                .thenAnswer(_ -> Optional.ofNullable(persistedKey.get()));
        lenient().when(signingKeyRepository.save(any(RestoreSigningKey.class))).thenAnswer(inv -> {
            RestoreSigningKey saved = inv.getArgument(0);
            persistedKey.set(saved);
            return saved;
        });
    }

    @Test
    void mintAndDecode_supportsFullAndMinimalUserAndCachesDecoder() {
        User fullUser = new User();
        fullUser.setUsername("alice");
        fullUser.setProviderUserId("kc-alice");
        fullUser.setEmail("alice@example.com");
        fullUser.setFirstName("Alice");
        fullUser.setLastName("Smith");

        String token = service.mintAccessToken(fullUser, List.of("ROLE_ADMIN"));
        JwtDecoder decoder1 = service.getJwtDecoder();
        JwtDecoder decoder2 = service.getJwtDecoder();
        assertSame(decoder1, decoder2);

        Jwt decoded = decoder1.decode(token);
        assertEquals("kc-alice", decoded.getSubject());
        assertEquals("alice@example.com", decoded.getClaimAsString("email"));
        assertEquals("Alice", decoded.getClaimAsString("given_name"));
        assertEquals("Smith", decoded.getClaimAsString("family_name"));
        assertEquals(List.of("ROLE_ADMIN"), decoded.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES));

        // Minimal user with null providerUserId/email/names and null authorities
        User minimalUser = new User();
        minimalUser.setUsername("bob");
        String minimalToken = service.mintAccessToken(minimalUser, null);
        Jwt decodedMinimal = decoder1.decode(minimalToken);
        assertEquals("bob", decodedMinimal.getSubject());
        assertNull(decodedMinimal.getClaimAsString("email"));
        assertEquals(List.of(), decodedMinimal.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES));

        verify(signingKeyRepository, times(1)).save(any(RestoreSigningKey.class));
    }

    @Test
    void decoder_rejectsWrongTokenTypeAndForeignSigningKey() throws Exception {
        User user = new User();
        user.setUsername("alice");
        service.mintAccessToken(user, List.of());

        ECKey sameKey = ECKey.parse(persistedKey.get().getJwkJson());
        JWTClaimsSet wrongTypeClaims = new JWTClaimsSet.Builder()
                .issuer(RestoreSessionJwtService.RESTORE_SESSION_ISSUER)
                .subject("alice")
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim(RestoreSessionJwtService.CLAIM_TOKEN_TYPE, "other_type")
                .build();
        SignedJWT wrongTypeJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(sameKey.getKeyID()).build(),
                wrongTypeClaims
        );
        wrongTypeJwt.sign(new ECDSASigner(sameKey));
        String wrongTypeSerialized = wrongTypeJwt.serialize();

        JwtDecoder decoder = service.getJwtDecoder();
        assertThrows(JwtException.class, () -> decoder.decode(wrongTypeSerialized));

        // Token signed by a completely different EC key
        ECKey foreignKey = new ECKeyGenerator(Curve.P_256).keyID("foreign").generate();
        SignedJWT foreignJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(sameKey.getKeyID()).build(),
                new JWTClaimsSet.Builder()
                        .issuer(RestoreSessionJwtService.RESTORE_SESSION_ISSUER)
                        .subject("alice")
                        .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                        .claim(RestoreSessionJwtService.CLAIM_TOKEN_TYPE, RestoreSessionJwtService.TOKEN_TYPE_RESTORE_SESSION)
                        .build()
        );
        foreignJwt.sign(new ECDSASigner(foreignKey));
        String foreignSerialized = foreignJwt.serialize();
        assertThrows(JwtException.class, () -> decoder.decode(foreignSerialized));
    }

    @Test
    void signingKeyCreation_usesRequiresNewTransactionAndDoesNotCacheOnRollback() {
        org.springframework.transaction.PlatformTransactionManager txManager = mock(org.springframework.transaction.PlatformTransactionManager.class);
        org.springframework.transaction.TransactionStatus status = new org.springframework.transaction.support.SimpleTransactionStatus();
        when(txManager.getTransaction(any())).thenReturn(status);
        doThrow(new RuntimeException("Simulated DB commit failure")).doNothing().when(txManager).commit(status);

        RestoreSessionJwtService txService = new RestoreSessionJwtService(
                signingKeyRepository, new PorturlProperties(), txManager);

        User user = new User();
        user.setUsername("tx-user");

        // First call fails on commit -> key must NOT be cached
        assertThrows(RuntimeException.class, () -> txService.mintAccessToken(user, List.of("ROLE_USER")));
        persistedKey.set(null);

        // Second call commits cleanly -> creates and caches key
        String token = txService.mintAccessToken(user, List.of("ROLE_USER"));
        assertNotNull(token);
        assertNotNull(persistedKey.get());
        verify(txManager, times(2)).getTransaction(argThat(def ->
                def != null && def.getPropagationBehavior() == org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        verify(txManager, times(2)).commit(status);
    }
}
