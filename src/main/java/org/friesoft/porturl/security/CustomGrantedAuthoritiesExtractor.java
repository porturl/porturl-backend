package org.friesoft.porturl.security;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.UserRepository;
import org.friesoft.porturl.service.UserService;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class CustomGrantedAuthoritiesExtractor {

    private final UserRepository userRepository;
    private final JsonMapper jsonMapper;

    public CustomGrantedAuthoritiesExtractor(UserRepository userRepository, JsonMapper jsonMapper) {
        this.userRepository = userRepository;
        this.jsonMapper = jsonMapper;
    }

    @Transactional
    public synchronized Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        String providerUserId = jwt.getSubject();

        // 0. Handle PortUrl Restore-Session bearers BEFORE any user provisioning so an unexpired
        // restore JWT can never recreate an administratively deleted local account.
        if (RestoreSessionJwtService.RESTORE_SESSION_ISSUER.equals(jwt.getClaimAsString("iss"))) {
            if (providerUserId == null || providerUserId.isBlank()
                    || userRepository.findByProviderUserId(providerUserId).isEmpty()) {
                log.warn("Rejecting restore-session bearer for missing or deleted local user");
                throw new InvalidBearerTokenException("Restored session user no longer exists");
            }
            List<GrantedAuthority> authorities = new java.util.ArrayList<>();
            List<String> restoredAuthorities = jwt.getClaimAsStringList(RestoreSessionJwtService.CLAIM_AUTHORITIES);
            if (restoredAuthorities != null) {
                restoredAuthorities.stream()
                        .filter(a -> a != null && !a.isBlank())
                        .map(SimpleGrantedAuthority::new)
                        .forEach(authorities::add);
            }
            return authorities;
        }

        String email = UserService.normalizeBlank(jwt.getClaimAsString("email"));
        String firstName = UserService.normalizeBlank(jwt.getClaimAsString("given_name"));
        String lastName = UserService.normalizeBlank(jwt.getClaimAsString("family_name"));
        String username = jwt.getClaimAsString("preferred_username");
        if (username == null) {
            username = email;
        }
        if (username == null) {
            username = providerUserId;
        }

        final String finalUsername = username;

        userRepository.findByProviderUserId(providerUserId)
                .or(() -> userRepository.findByUsername(finalUsername).map(user -> {
                    String existingProviderId = UserService.normalizeBlank(user.getProviderUserId());
                    if (existingProviderId != null && !existingProviderId.equals(providerUserId)) {
                        log.warn("Username '{}' is already linked to a different Keycloak subject; refusing to overwrite existing providerUserId",
                                finalUsername);
                        return user;
                    }
                    user.setProviderUserId(providerUserId);
                    if (user.getEmail() == null && email != null) {
                        user.setEmail(email);
                    }
                    if (user.getFirstName() == null && firstName != null) {
                        user.setFirstName(firstName);
                    }
                    if (user.getLastName() == null && lastName != null) {
                        user.setLastName(lastName);
                    }
                    return userRepository.save(user);
                }))
                .orElseGet(() -> {
                    User newUser = new User();
                    newUser.setProviderUserId(providerUserId);
                    newUser.setUsername(finalUsername);
                    newUser.setEmail(email);
                    newUser.setFirstName(firstName);
                    newUser.setLastName(lastName);
                    return userRepository.save(newUser);
                });

        List<GrantedAuthority> authorities = new java.util.ArrayList<>();

        // 1. Extract Realm Roles
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess != null && realmAccess.containsKey("roles")) {
            List<String> roles = jsonMapper.convertValue(realmAccess.get("roles"), new TypeReference<>() {
            });
            roles.stream()
                    .map(role -> {
                        String r = role.toUpperCase();
                        if (!r.startsWith("ROLE_") && !r.startsWith("APP_")) {
                            r = "ROLE_" + r;
                        }
                        return new SimpleGrantedAuthority(r);
                    })
                    .forEach(authorities::add);
        }

        // 2. Extract Client Roles (for linked apps)
        // Format in JWT: "resource_access": { "client-id": { "roles": ["role1",
        // "role2"] } }
        Map<String, Object> resourceAccess = jwt.getClaimAsMap("resource_access");
        if (resourceAccess != null) {
            resourceAccess.forEach((clientId, access) -> {
                Map<String, Object> accessMap = jsonMapper.convertValue(access, new TypeReference<>() {
                });
                if (accessMap.containsKey("roles")) {
                    List<String> roles = jsonMapper.convertValue(accessMap.get("roles"), new TypeReference<>() {
                    });
                    roles.stream()
                            .map(role -> new SimpleGrantedAuthority("APP_" + clientId + "_" + role))
                            .forEach(authorities::add);
                }
            });
        }

        return authorities;
    }
}
