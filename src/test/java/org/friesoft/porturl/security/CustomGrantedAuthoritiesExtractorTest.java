package org.friesoft.porturl.security;

import tools.jackson.databind.json.JsonMapper;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomGrantedAuthoritiesExtractorTest {

    @Mock
    private UserRepository userRepository;

    private JsonMapper jsonMapper;

    private CustomGrantedAuthoritiesExtractor extractor;

    @Mock
    private Jwt jwt;

    @BeforeEach
    void setUp() {
        jsonMapper = new JsonMapper();
        extractor = new CustomGrantedAuthoritiesExtractor(userRepository, jsonMapper);
        lenient().when(jwt.getClaimAsString("iss")).thenReturn(null);
    }

    @Test
    void testExtractAuthorities_UserExists() {
        when(jwt.getSubject()).thenReturn("sub-123");
        when(jwt.getClaimAsString("preferred_username")).thenReturn("testuser");
        when(jwt.getClaimAsString("email")).thenReturn("test@example.com");
        when(jwt.getClaimAsString("given_name")).thenReturn("Test");
        when(jwt.getClaimAsString("family_name")).thenReturn("User");

        User existingUser = new User();
        existingUser.setUsername("testuser");
        existingUser.setProviderUserId("sub-123");

        when(userRepository.findByProviderUserId("sub-123")).thenReturn(Optional.of(existingUser));

        Map<String, Object> realmAccess = new HashMap<>();
        realmAccess.put("roles", List.of("admin", "APP_SOME_ACCESS"));
        when(jwt.getClaimAsMap("realm_access")).thenReturn(realmAccess);

        Map<String, Object> resourceAccess = new HashMap<>();
        Map<String, Object> clientAccess = new HashMap<>();
        clientAccess.put("roles", List.of("editor"));
        resourceAccess.put("my-client", clientAccess);
        when(jwt.getClaimAsMap("resource_access")).thenReturn(resourceAccess);

        Collection<GrantedAuthority> authorities = extractor.extractAuthorities(jwt);

        assertNotNull(authorities);
        assertEquals(3, authorities.size());

        List<String> authorityStrings = authorities.stream().map(GrantedAuthority::getAuthority).toList();
        assertTrue(authorityStrings.contains("ROLE_ADMIN"));
        assertTrue(authorityStrings.contains("APP_SOME_ACCESS"));
        assertTrue(authorityStrings.contains("APP_my-client_editor"));

        verify(userRepository, never()).save(any());
    }

    @Test
    void testExtractAuthorities_UserDoesNotExist_CreatesUser() {
        when(jwt.getSubject()).thenReturn("sub-new");
        when(jwt.getClaimAsString("preferred_username")).thenReturn(null);
        when(jwt.getClaimAsString("email")).thenReturn(null);
        when(jwt.getClaimAsString("given_name")).thenReturn("Grace");
        when(jwt.getClaimAsString("family_name")).thenReturn("Hopper");

        when(userRepository.findByProviderUserId("sub-new")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("sub-new")).thenReturn(Optional.empty());

        when(jwt.getClaimAsMap("realm_access")).thenReturn(null);
        when(jwt.getClaimAsMap("resource_access")).thenReturn(null);

        extractor.extractAuthorities(jwt);

        verify(userRepository, times(1)).save(argThat(u ->
                "sub-new".equals(u.getProviderUserId())
                        && "Grace".equals(u.getFirstName())
                        && "Hopper".equals(u.getLastName())));
    }

    @Test
    void testExtractAuthorities_UsernameMatchWithExistingProviderId_DoesNotOverwriteBinding() {
        when(jwt.getSubject()).thenReturn("sub-attacker");
        when(jwt.getClaimAsString("preferred_username")).thenReturn("alice");
        when(jwt.getClaimAsString("email")).thenReturn("alice@example.com");
        when(jwt.getClaimAsString("given_name")).thenReturn("Alice");
        when(jwt.getClaimAsString("family_name")).thenReturn("Smith");

        User existing = new User();
        existing.setUsername("alice");
        existing.setProviderUserId("sub-original");
        existing.setEmail("alice@example.com");

        when(userRepository.findByProviderUserId("sub-attacker")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(existing));
        when(jwt.getClaimAsMap("realm_access")).thenReturn(null);
        when(jwt.getClaimAsMap("resource_access")).thenReturn(null);

        extractor.extractAuthorities(jwt);

        assertEquals("sub-original", existing.getProviderUserId());
        verify(userRepository, never()).save(any());
    }

    @Test
    void testExtractAuthorities_RestoreSessionJwt() {
        when(jwt.getSubject()).thenReturn("sub-restored");
        when(jwt.getClaimAsString("iss")).thenReturn(RestoreSessionJwtService.RESTORE_SESSION_ISSUER);
        when(jwt.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES))
                .thenReturn(List.of("ROLE_ADMIN", "APP_GRAFANA_ACCESS"));

        User existing = new User();
        existing.setUsername("alice");
        existing.setProviderUserId("sub-restored");
        when(userRepository.findByProviderUserId("sub-restored")).thenReturn(Optional.of(existing));

        Collection<GrantedAuthority> authorities = extractor.extractAuthorities(jwt);
        List<String> names = authorities.stream().map(GrantedAuthority::getAuthority).toList();
        assertEquals(List.of("ROLE_ADMIN", "APP_GRAFANA_ACCESS"), names);
        verify(userRepository, never()).save(any());
    }

    @Test
    void testExtractAuthorities_RestoreSessionJwtRejectsDeletedUserWithoutProvisioning() {
        when(jwt.getSubject()).thenReturn("sub-deleted");
        when(jwt.getClaimAsString("iss")).thenReturn(RestoreSessionJwtService.RESTORE_SESSION_ISSUER);
        when(userRepository.findByProviderUserId("sub-deleted")).thenReturn(Optional.empty());

        assertThrows(
                org.springframework.security.oauth2.server.resource.InvalidBearerTokenException.class,
                () -> extractor.extractAuthorities(jwt)
        );
        verify(userRepository, never()).findByUsername(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void testExtractAuthorities_RealRestoreSessionJwtWithNonUrlIssuer() {
        Jwt realJwt = Jwt.withTokenValue("eyJhbGciOiJFUzI1NiJ9.payload.sig")
                .header("alg", "ES256")
                .claim("iss", RestoreSessionJwtService.RESTORE_SESSION_ISSUER)
                .claim("sub", "sub-real-restored")
                .claim("preferred_username", "alice")
                .claim("email", "alice@example.com")
                .claim(RestoreSessionJwtService.CLAIM_AUTHORITIES, List.of("ROLE_USER", "APP_PORTURL_ACCESS", " "))
                .build();

        User existing = new User();
        existing.setUsername("alice");
        existing.setProviderUserId("sub-real-restored");
        when(userRepository.findByProviderUserId("sub-real-restored")).thenReturn(Optional.of(existing));

        Collection<GrantedAuthority> authorities = extractor.extractAuthorities(realJwt);
        List<String> names = authorities.stream().map(GrantedAuthority::getAuthority).toList();
        assertEquals(List.of("ROLE_USER", "APP_PORTURL_ACCESS"), names);
    }
}
