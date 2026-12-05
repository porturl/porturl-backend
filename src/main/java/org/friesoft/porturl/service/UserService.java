package org.friesoft.porturl.service;

import lombok.extern.slf4j.Slf4j;
import org.keycloak.representations.idm.UserRepresentation;
import jakarta.ws.rs.core.Response;
import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.ApplicationRepository;
import org.friesoft.porturl.repositories.UserRepository;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.RoleRepresentation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final Keycloak keycloakAdminClient;
    private final Keycloak masterKeycloakAdminClient;
    private final PorturlProperties properties;

    private static final Set<String> INTERNAL_ROLES = Set.of("uma_authorization", "offline_access", "FACTOR_BEARER");

    public UserService(UserRepository userRepository,
                       ApplicationRepository applicationRepository,
                       @org.springframework.beans.factory.annotation.Qualifier("keycloakAdmin") Keycloak keycloakAdminClient,
                       @org.springframework.beans.factory.annotation.Qualifier("masterKeycloakAdmin") Keycloak masterKeycloakAdminClient,
                       PorturlProperties properties) {
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.keycloakAdminClient = keycloakAdminClient;
        this.masterKeycloakAdminClient = masterKeycloakAdminClient;
        this.properties = properties;
    }

    private List<String> filterInternalRoles(Collection<String> roles) {
        return roles.stream()
                .filter(r -> !INTERNAL_ROLES.contains(r) && !r.startsWith("default-roles-"))
                .collect(Collectors.toList());
    }

    private Keycloak getKeycloakAdminClient(String targetRealm) {
        String localRealm = getRealm();
        if (targetRealm == null || targetRealm.isBlank() || targetRealm.equals(localRealm)) {
            return keycloakAdminClient;
        }
        return masterKeycloakAdminClient;
    }

    public Optional<User> findByProviderUserId(String providerUserId) {
        return userRepository.findByProviderUserId(providerUserId);
    }

    public Collection<? extends GrantedAuthority> getCurrentUserRoles() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            List<String> roles = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toList());
            return filterInternalRoles(roles).stream()
                    .map(org.springframework.security.core.authority.SimpleGrantedAuthority::new)
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not authenticated");
        }
        return findByProviderUserId(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public Optional<User> findCurrentUserOptional() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            return Optional.empty();
        }
        String subject = authentication.getName();
        Optional<User> byProvider = findByProviderUserId(subject);
        if (byProvider.isPresent()) {
            return byProvider;
        }
        if (authentication.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt) {
            String preferredUsername = jwt.getClaimAsString("preferred_username");
            if (preferredUsername != null && !preferredUsername.isBlank()) {
                return userRepository.findByUsername(preferredUsername);
            }
        }
        return userRepository.findByUsername(subject);
    }

    @org.springframework.transaction.annotation.Transactional
    public User getOrProvisionCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not authenticated");
        }
        Optional<User> existing = findCurrentUserOptional();
        if (existing.isPresent()) {
            return existing.get();
        }
        String subject = authentication.getName();
        String username = subject;
        String email = null;
        if (authentication.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt) {
            String preferred = jwt.getClaimAsString("preferred_username");
            if (preferred != null && preferred.length() >= 3) {
                username = preferred;
            }
            email = jwt.getClaimAsString("email");
        }
        if (username == null || username.length() < 3) {
            username = "user_" + (subject != null ? subject : UUID.randomUUID().toString());
        }
        User newUser = new User();
        newUser.setProviderUserId(subject);
        newUser.setUsername(username);
        newUser.setEmail(email);
        return userRepository.save(newUser);
    }

    public User updateCurrentUser(org.friesoft.porturl.dto.UserUpdateRequest request) {
        User user = getCurrentUser();
        if (request.getImage() != null) {
            user.setImage(request.getImage());
        }
        return userRepository.save(user);
    }

    public User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public User save(org.friesoft.porturl.dto.User userDto) {
        String realm = getRealm();
        
        // 1. Create in Keycloak
        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setUsername(userDto.getUsername());
        kcUser.setEmail(userDto.getEmail());
        kcUser.setEnabled(true);
        kcUser.setEmailVerified(userDto.getEmail() != null);

        try (Response response = keycloakAdminClient.realm(realm).users().create(kcUser)) {
            if (response.getStatus() != 201) {
                if (response.getStatus() == 409) {
                    // User might already exist in Keycloak, try to find them by username
                    List<UserRepresentation> existing = keycloakAdminClient.realm(realm).users().search(userDto.getUsername(), true);
                    if (!existing.isEmpty()) {
                        kcUser = existing.get(0);
                    } else {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "User already exists in Keycloak but could not be retrieved");
                    }
                } else {
                    String error = response.readEntity(String.class);
                    log.error("Failed to create user in Keycloak. Status: {}, Error: {}", response.getStatus(), error);
                    throw new ResponseStatusException(HttpStatus.valueOf(response.getStatus()), "Failed to create user in Keycloak");
                }
            } else {
                // Get the created user's ID from the Location header
                String userId = response.getLocation().getPath().replaceAll(".*/([^/]+)$", "$1");
                kcUser = keycloakAdminClient.realm(realm).users().get(userId).toRepresentation();
            }
        }

        // 2. Create in local DB
        User user = new User();
        user.setUsername(userDto.getUsername());
        user.setEmail(userDto.getEmail());
        user.setProviderUserId(kcUser.getId());
        user.setImage(userDto.getImage());
        return userRepository.save(user);
    }

    public User update(Long id, org.friesoft.porturl.dto.User userDto) {
        User user = findById(id);
        
        if (userDto.getUsername() != null) {
            user.setUsername(userDto.getUsername());
        }
        user.setEmail(userDto.getEmail()); // Email can be set to null
        if (userDto.getProviderUserId() != null) {
            user.setProviderUserId(userDto.getProviderUserId());
        }
        if (userDto.getImage() != null) {
            user.setImage(userDto.getImage());
        }
        User savedUser = userRepository.save(user);

        // Sync with Keycloak
        if (savedUser.getProviderUserId() != null) {
            try {
                String realm = getRealm();
                UserRepresentation kcUser = keycloakAdminClient.realm(realm).users().get(savedUser.getProviderUserId()).toRepresentation();
                kcUser.setEmail(savedUser.getEmail());
                kcUser.setUsername(savedUser.getUsername());
                keycloakAdminClient.realm(realm).users().get(savedUser.getProviderUserId()).update(kcUser);
            } catch (Exception e) {
                // Log warning but don't fail the local update
            }
        }

        return savedUser;
    }

    public void delete(Long id) {
        User user = findById(id);
        
        // 1. Delete from Keycloak
        if (user.getProviderUserId() != null) {
            try {
                String realm = getRealm();
                keycloakAdminClient.realm(realm).users().get(user.getProviderUserId()).remove();
            } catch (Exception e) {
                // Log warning
            }
        }

        // 2. Delete from local DB
        userRepository.delete(user);
    }

    public Page<org.friesoft.porturl.dto.User> findAll(Pageable pageable, String q) {
        List<User> allUsers = userRepository.findAll(pageable.getSort());
        List<org.friesoft.porturl.dto.User> filteredUsers = allUsers.stream()
                .filter(user -> q == null || q.isEmpty() || 
                        (user.getEmail() != null && user.getEmail().toLowerCase().contains(q.toLowerCase())) ||
                        (user.getUsername() != null && user.getUsername().toLowerCase().contains(q.toLowerCase())))
                .map(this::mapToDto)
                .collect(Collectors.toList());

        int start = (int) pageable.getOffset();
        int end = Math.min((start + pageable.getPageSize()), filteredUsers.size());

        if (start > filteredUsers.size()) {
            return new PageImpl<>(List.of(), pageable, filteredUsers.size());
        }

        return new PageImpl<>(filteredUsers.subList(start, end), pageable, filteredUsers.size());
    }

    public org.friesoft.porturl.dto.User mapToDto(User user) {
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setProviderUserId(user.getProviderUserId());
        dto.setImage(user.getImage());
        dto.setImageUrl(user.getImageUrl());
        return dto;
    }

    private String getRealm() {
        if (properties.getKeycloak().getRealm() != null && !properties.getKeycloak().getRealm().isBlank()) {
            return properties.getKeycloak().getRealm();
        }
        return properties.getKeycloak().getAdmin().getRealm();
    }

    private String getAccessRoleName(org.friesoft.porturl.entities.Application app) {
        String appNameUpper = app.getName().toUpperCase().replaceAll("\s+", "_");
        return "APP_" + appNameUpper + "_ACCESS";
    }

    public List<String> getUserRoles(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        String realm = getRealm();

        // 1. Get realm roles (includes unlinked app roles with ROLE_ prefix AND all centralized APP_..._ACCESS roles)
        List<String> userRoles = new ArrayList<>(keycloakAdminClient.realm(realm).users().get(user.getProviderUserId())
                .roles().realmLevel().listEffective().stream()
                .map(RoleRepresentation::getName)
                .toList());

        // 2. Fetch Client Roles for Linked Apps (potentially across realms)
        // Optimization: Cache target user IDs per realm
        Map<String, String> targetUserIdsCache = new HashMap<>();
        String username = keycloakAdminClient.realm(realm).users().get(user.getProviderUserId()).toRepresentation().getUsername();

        applicationRepository.findAll().stream()
                .forEach(app -> {
                    if (app.getClientId() != null && !app.getClientId().isBlank()) {
                        try {
                            String targetRealm = (app.getRealm() != null && !app.getRealm().isBlank()) ? app.getRealm() : realm;

                            String targetUserId = targetUserIdsCache.computeIfAbsent(targetRealm, r -> {
                                List<org.keycloak.representations.idm.UserRepresentation> users = getKeycloakAdminClient(r).realm(r).users().search(username);
                                return users.stream()
                                        .filter(u -> u.getUsername().equalsIgnoreCase(username))
                                        .map(org.keycloak.representations.idm.UserRepresentation::getId)
                                        .findFirst()
                                        .orElse(null);
                            });

                            if (targetUserId != null) {
                                String clientUuid = getKeycloakAdminClient(targetRealm).realm(targetRealm).clients().findByClientId(app.getClientId()).get(0).getId();
                                List<RoleRepresentation> clientRoles = getKeycloakAdminClient(targetRealm).realm(targetRealm).users().get(targetUserId).roles().clientLevel(clientUuid).listAll();

                                clientRoles.forEach(r -> {
                                    // Format: APP_{id}_{roleName} to avoid collisions between apps
                                    userRoles.add("APP_" + app.getId() + "_" + r.getName());
                                });
                            }
                        } catch (Exception e) {
                            // Log and ignore
                        }
                    }
                });

        return filterInternalRoles(userRoles);
    }
}
