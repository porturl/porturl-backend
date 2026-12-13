package org.friesoft.porturl.service;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import lombok.extern.slf4j.Slf4j;
import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.entities.Application;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.ApplicationRepository;
import org.friesoft.porturl.repositories.UserRepository;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.IdentityProvidersResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final Keycloak keycloakAdminClient;
    private final Keycloak masterKeycloakAdminClient;
    private final PorturlProperties properties;
    private final ReentrantLock[] userSyncLocks = createLockStripe();

    private static final Set<String> INTERNAL_ROLES = Set.of("uma_authorization", "offline_access", "FACTOR_BEARER");
    private static final Pattern REALM_FROM_ISSUER_PATTERN = Pattern.compile("/realms/([^/?#]+)");
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_LOCAL_PART_LENGTH = 64;
    static final String UPDATE_PASSWORD_ACTION = "UPDATE_PASSWORD";

    private static ReentrantLock[] createLockStripe() {
        ReentrantLock[] locks = new ReentrantLock[64];
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new ReentrantLock();
        }
        return locks;
    }

    private ReentrantLock lockForUser(Long id) {
        return userSyncLocks[Math.floorMod(Objects.hashCode(id), userSyncLocks.length)];
    }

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

    public static String normalizeBlank(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
        String firstName = null;
        String lastName = null;
        if (authentication.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt) {
            String preferred = jwt.getClaimAsString("preferred_username");
            if (preferred != null && preferred.length() >= 3) {
                username = preferred;
            }
            email = normalizeBlank(jwt.getClaimAsString("email"));
            firstName = normalizeBlank(jwt.getClaimAsString("given_name"));
            lastName = normalizeBlank(jwt.getClaimAsString("family_name"));
        }
        if (username == null || username.length() < 3) {
            username = "user_" + (subject != null ? subject : UUID.randomUUID().toString());
        }
        User newUser = new User();
        newUser.setProviderUserId(subject);
        newUser.setUsername(username);
        newUser.setEmail(email);
        newUser.setFirstName(firstName);
        newUser.setLastName(lastName);
        return userRepository.save(newUser);
    }

    @org.springframework.transaction.annotation.Transactional
    public User updateCurrentUser(org.friesoft.porturl.dto.UserUpdateRequest request) {
        User current = getCurrentUser();
        ReentrantLock lock = lockForUser(current.getId());
        lock.lock();
        try {
            // Re-read inside the lock so we never operate on a stale snapshot
            User user = current.getId() != null ? findById(current.getId()) : current;
            String previousUsername = user.getUsername();
            String previousFirstName = user.getFirstName();
            String previousLastName = user.getLastName();

            if (request.getImage() != null) {
                user.setImage(normalizeBlank(request.getImage()));
            }
            if (request.getFirstName() != null) {
                user.setFirstName(normalizeBlank(request.getFirstName()));
            }
            if (request.getLastName() != null) {
                user.setLastName(normalizeBlank(request.getLastName()));
            }

            boolean keycloakFieldsChanged = !Objects.equals(previousFirstName, user.getFirstName())
                    || !Objects.equals(previousLastName, user.getLastName());

            User savedUser = userRepository.save(user);
            userRepository.flush();
            if (keycloakFieldsChanged) {
                syncUserAttributesToKeycloak(savedUser, previousUsername, false);
            }
            return savedUser;
        } finally {
            lock.unlock();
        }
    }

    public User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public User save(org.friesoft.porturl.dto.User userDto) {
        return save(userDto, true);
    }

    public User save(org.friesoft.porturl.dto.User userDto, boolean allowPasswordSetupEmail) {
        String realm = getRealm();
        String username = normalizeBlank(userDto.getUsername());
        String email = normalizeBlank(userDto.getEmail());
        String firstName = normalizeBlank(userDto.getFirstName());
        String lastName = normalizeBlank(userDto.getLastName());
        String image = normalizeBlank(userDto.getImage());

        // 1. Create in Keycloak (profile picture stays strictly in PortUrl)
        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setUsername(username);
        kcUser.setEmail(email);
        kcUser.setFirstName(firstName);
        kcUser.setLastName(lastName);
        kcUser.setEnabled(true);
        kcUser.setEmailVerified(email != null);
        boolean sendPasswordSetupEmail = allowPasswordSetupEmail && shouldSendPasswordSetupEmail(email);
        if (sendPasswordSetupEmail) {
            // Ensure the user is forced to choose a password even if the email link expires
            kcUser.setRequiredActions(new ArrayList<>(List.of(UPDATE_PASSWORD_ACTION)));
        }

        boolean createdInKeycloak = false;
        try (Response response = keycloakAdminClient.realm(realm).users().create(kcUser)) {
            if (response.getStatus() != 201) {
                if (response.getStatus() == 409) {
                    // User might already exist in Keycloak, try to find them by username
                    List<UserRepresentation> existing = keycloakAdminClient.realm(realm).users().search(username, true);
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
                createdInKeycloak = true;
            }
        }

        // 2. Create in local DB before scheduling the setup email so a DB failure or rollback does not emit an email
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setFirstName(firstName != null ? firstName : normalizeBlank(kcUser.getFirstName()));
        user.setLastName(lastName != null ? lastName : normalizeBlank(kcUser.getLastName()));
        user.setProviderUserId(kcUser.getId());
        user.setImage(image);
        User savedUser = userRepository.save(user);

        // Only newly created users get the email; pre-existing Keycloak accounts keep their credentials
        if (createdInKeycloak && sendPasswordSetupEmail) {
            dispatchPasswordSetupEmailAfterCommit(savedUser.getId(), email, realm, kcUser.getId(), username);
        }

        return savedUser;
    }

    private void dispatchPasswordSetupEmailAfterCommit(
            Long savedUserId, String expectedEmail, String realm, String kcUserId, String username) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendPasswordSetupEmail(savedUserId, expectedEmail, realm, kcUserId, username);
                }
            });
        } else {
            sendPasswordSetupEmail(savedUserId, expectedEmail, realm, kcUserId, username);
        }
    }

    private boolean shouldSendPasswordSetupEmail(String email) {
        if (!properties.getSecurity().isEnabled()) {
            log.info("PortUrl security is disabled; skipping automatic Keycloak password setup email");
            return false;
        }
        PorturlProperties.Keycloak.PasswordSetupEmail config = properties.getKeycloak().getPasswordSetupEmail();
        if (config == null || !config.isEnabled()) {
            return false;
        }
        if (email == null) {
            log.info("New user has no email address; skipping Keycloak password setup email");
            return false;
        }
        return true;
    }

    /**
     * Asks Keycloak to email the user a link to set their password (UPDATE_PASSWORD action).
     * Queries current committed DB state (bypassing Hibernate's L1 cache) and verifies the
     * Keycloak email still matches before sending, under the per-user lock. Failures are logged
     * without aborting user creation; the email can be re-sent via {@link #sendPasswordEmail(Long)}.
     */
    private void sendPasswordSetupEmail(
            Long savedUserId, String expectedEmail, String realm, String kcUserId, String username) {
        ReentrantLock lock = lockForUser(savedUserId);
        lock.lock();
        try {
            if (savedUserId != null) {
                Optional<UserRepository.UserIdentityProjection> currentLocal =
                        userRepository.findCurrentIdentityById(savedUserId);
                if (currentLocal.isEmpty()
                        || !kcUserId.equals(normalizeBlank(currentLocal.get().getProviderUserId()))
                        || !expectedEmail.equalsIgnoreCase(normalizeBlank(currentLocal.get().getEmail()))) {
                    log.warn("Skipping Keycloak password setup email for user '{}': local user was deleted or modified before dispatch",
                            username);
                    return;
                }
            }
            UserResource userResource = keycloakAdminClient.realm(realm).users().get(kcUserId);
            UserRepresentation currentKc = userResource.toRepresentation();
            String kcEmail = currentKc != null ? normalizeBlank(currentKc.getEmail()) : null;
            if (kcEmail == null || !expectedEmail.equalsIgnoreCase(kcEmail)) {
                log.warn("Skipping Keycloak password setup email for user '{}': Keycloak email no longer matches created email",
                        username);
                return;
            }
            executePasswordEmail(userResource);
            log.info("Sent Keycloak password setup email to new user '{}'", username);
        } catch (WebApplicationException e) {
            log.warn("Failed to send Keycloak password setup email to user '{}' (status {}): {}. "
                            + "Check the SMTP settings of realm '{}'.",
                    username, e.getResponse() != null ? e.getResponse().getStatus() : "n/a",
                    Optional.ofNullable(extractKeycloakError(e)).orElse(e.getMessage()), realm);
        } catch (RuntimeException e) {
            log.warn("Failed to send Keycloak password setup email to user '{}': {}", username, e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    private void executePasswordEmail(UserResource userResource) {
        PorturlProperties.Keycloak.PasswordSetupEmail config = properties.getKeycloak().getPasswordSetupEmail();
        String clientId = config != null ? normalizeBlank(config.getClientId()) : null;
        String redirectUri = config != null ? normalizeBlank(config.getRedirectUri()) : null;
        Integer lifespan = config != null ? config.getLifespan() : null;
        if (redirectUri != null && clientId == null) {
            log.warn("porturl.keycloak.password-setup-email.redirect-uri is set without a client-id; ignoring redirect");
            redirectUri = null;
        }
        userResource.executeActionsEmail(clientId, redirectUri, lifespan, List.of(UPDATE_PASSWORD_ACTION));
    }

    /**
     * (Re-)sends the Keycloak "set password" email to an existing user, e.g. when the user forgot their
     * password or the original email went to a wrong address. Unlike the automatic email on creation,
     * errors are reported to the caller and this works regardless of the {@code enabled} flag.
     */
    public void sendPasswordEmail(Long id) {
        if (!properties.getSecurity().isEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Password email endpoint is disabled when PortUrl security is disabled");
        }
        ReentrantLock lock = lockForUser(id);
        lock.lock();
        try {
            User user = findById(id);
            String localEmail = normalizeBlank(user.getEmail());
            if (localEmail == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User has no email address");
            }
            String kcUserId = normalizeBlank(user.getProviderUserId());
            if (kcUserId == null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "User is not linked to a Keycloak account");
            }
            String realm = getRealm();
            try {
                UserResource userResource = keycloakAdminClient.realm(realm).users().get(kcUserId);
                UserRepresentation kcUser = userResource.toRepresentation();
                if (kcUser == null) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found in Keycloak");
                }
                String kcEmail = normalizeBlank(kcUser.getEmail());
                if (kcEmail == null || !localEmail.equalsIgnoreCase(kcEmail)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Keycloak user email does not match PortUrl user email; align the email in Keycloak and PortUrl before retrying");
                }
                executePasswordEmail(userResource);
                log.info("Sent Keycloak password email to user '{}'", user.getUsername());
            } catch (WebApplicationException e) {
                int status = e.getResponse() != null ? e.getResponse().getStatus() : 502;
                String detail = extractKeycloakError(e);
                log.error("Failed to send Keycloak password email to user '{}'. Status: {}, Detail: {}",
                        user.getUsername(), status, detail, e);
                if (status == 404) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found in Keycloak", e);
                }
                if (status == 400) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Keycloak rejected the email request" + (detail != null ? ": " + detail : ""), e);
                }
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Keycloak could not send the email. Check the SMTP settings of realm '" + realm + "'.", e);
            } catch (jakarta.ws.rs.ProcessingException e) {
                log.error("Could not reach Keycloak to send password email to user '{}'", user.getUsername(), e);
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not reach Keycloak", e);
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Validates that a (non-blank, syntactically valid) email address is present. Used by the admin
     * user endpoints, where an email is mandatory so the user can receive the password email.
     */
    public static void requireValidEmail(String email) {
        String normalized = normalizeBlank(email);
        if (normalized == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required");
        }
        if (!isValidEmail(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid email address");
        }
    }

    private static boolean isValidEmail(String email) {
        if (email.getBytes(StandardCharsets.UTF_8).length > MAX_EMAIL_LENGTH) {
            return false;
        }
        int atIndex = email.lastIndexOf('@');
        if (atIndex <= 0 || atIndex == email.length() - 1) {
            return false;
        }
        String local = email.substring(0, atIndex);
        if (local.getBytes(StandardCharsets.UTF_8).length > MAX_LOCAL_PART_LENGTH) {
            return false;
        }
        String domain = email.substring(atIndex + 1);
        return isValidLocalPart(local) && isValidDomain(domain);
    }

    private static boolean isValidLocalPart(String local) {
        if (local.startsWith("\"")) {
            if (local.length() < 3 || !local.endsWith("\"")) {
                return false;
            }
            for (int i = 1; i < local.length() - 1; i++) {
                char c = local.charAt(i);
                if (c < 0x20 || c == 0x7F) {
                    return false;
                }
                if (c == '\\') {
                    if (i + 1 >= local.length() - 1) {
                        return false;
                    }
                    char escaped = local.charAt(++i);
                    if (escaped < 0x20 || escaped == 0x7F) {
                        return false;
                    }
                } else if (c == '"') {
                    return false;
                }
            }
            return true;
        }
        if (local.startsWith(".") || local.endsWith(".")) {
            return false;
        }
        boolean previousDot = false;
        for (int i = 0; i < local.length(); i++) {
            char c = local.charAt(i);
            if (c <= 0x20 || c == 0x7F || Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '@' || c == '"') {
                return false;
            }
            if (c == '.') {
                if (previousDot) {
                    return false;
                }
                previousDot = true;
            } else {
                previousDot = false;
            }
        }
        return true;
    }

    private static boolean isValidDomain(String domain) {
        if (domain.startsWith(".") || domain.endsWith(".")) {
            return false;
        }
        boolean hasDot = false;
        boolean previousDot = false;
        for (int i = 0; i < domain.length(); i++) {
            char c = domain.charAt(i);
            if (c <= 0x20 || c == 0x7F || Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '@') {
                return false;
            }
            if (c == '.') {
                if (previousDot) {
                    return false;
                }
                hasDot = true;
                previousDot = true;
            } else {
                previousDot = false;
            }
        }
        return hasDot;
    }

    public User update(Long id, org.friesoft.porturl.dto.User userDto) {
        ReentrantLock lock = lockForUser(id);
        lock.lock();
        try {
            User user = findById(id);

            String previousUsername = user.getUsername();
            String previousEmail = user.getEmail();
            String previousFirstName = user.getFirstName();
            String previousLastName = user.getLastName();

            String newUsername = userDto.getUsername() != null ? normalizeBlank(userDto.getUsername()) : previousUsername;
            if (newUsername == null || newUsername.length() < 3) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username must be at least 3 characters");
            }
            String newEmail = normalizeBlank(userDto.getEmail());
            String newFirstName = normalizeBlank(userDto.getFirstName());
            String newLastName = normalizeBlank(userDto.getLastName());
            String newImage = normalizeBlank(userDto.getImage());

            String existingProviderUserId = normalizeBlank(user.getProviderUserId());
            String requestedProviderUserId = normalizeBlank(userDto.getProviderUserId());
            if (requestedProviderUserId != null && !requestedProviderUserId.equals(existingProviderUserId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Provider user ID cannot be set or reassigned through user update");
            }

            if (!Objects.equals(previousUsername, newUsername)) {
                userRepository.findByUsername(newUsername)
                        .filter(existing -> !Objects.equals(existing.getId(), id))
                        .ifPresent(existing -> {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
                        });
            }
            if (newEmail != null && !Objects.equals(previousEmail, newEmail)) {
                userRepository.findByEmail(newEmail)
                        .filter(existing -> !Objects.equals(existing.getId(), id))
                        .ifPresent(existing -> {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
                        });
            }

            user.setUsername(newUsername);
            user.setEmail(newEmail);
            user.setFirstName(newFirstName);
            user.setLastName(newLastName);
            // Profile picture is stored in PortUrl only, never synced to Keycloak
            user.setImage(newImage);

            boolean emailChanged = !Objects.equals(previousEmail, newEmail);
            boolean keycloakFieldsChanged = !Objects.equals(previousUsername, newUsername)
                    || emailChanged
                    || !Objects.equals(previousFirstName, newFirstName)
                    || !Objects.equals(previousLastName, newLastName);

            User savedUser = userRepository.save(user);
            userRepository.flush();

            if (keycloakFieldsChanged) {
                syncUserAttributesToKeycloak(savedUser, previousUsername, emailChanged);
            }

            return savedUser;
        } finally {
            lock.unlock();
        }
    }

    private record RealmUserRollback(String realm, String kcUserId, UserRepresentation previousState) {
    }

    private void syncUserAttributesToKeycloak(User savedUser, String previousUsername, boolean emailChanged) {
        String localRealm = getRealm();
        List<RealmUserRollback> updatedRealms = new ArrayList<>();

        try {
            // 1. Update in local Keycloak realm
            if (savedUser.getProviderUserId() != null && !savedUser.getProviderUserId().isBlank()) {
                UserResource localUserResource = keycloakAdminClient.realm(localRealm).users().get(savedUser.getProviderUserId());
                UserRepresentation kcUser = localUserResource.toRepresentation();
                if (kcUser != null) {
                    UserRepresentation snapshot = copyIdentityFields(kcUser);
                    applyIdentityFields(kcUser, savedUser, emailChanged);
                    localUserResource.update(kcUser);
                    updatedRealms.add(new RealmUserRollback(localRealm, savedUser.getProviderUserId(), snapshot));
                }
            }

            // 2. Propagate identity changes to cross-realms where this user exists
            Set<String> crossRealms = discoverCrossRealms(localRealm);
            for (String targetRealm : crossRealms) {
                syncUserInTargetRealm(targetRealm, previousUsername, savedUser, emailChanged, updatedRealms);
            }
        } catch (WebApplicationException e) {
            rollbackKeycloakUpdates(updatedRealms);
            int status = e.getResponse() != null ? e.getResponse().getStatus() : 502;
            String detail = extractKeycloakError(e);
            log.error("Keycloak rejected user update for '{}'. Status: {}, Detail: {}", savedUser.getUsername(), status, detail, e);
            if (status == 409) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Username or email already exists in Keycloak", e);
            }
            if (status == 400) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Keycloak rejected user update (if changing username, ensure 'Edit username' is enabled in Keycloak realm settings)"
                                + (detail != null ? ": " + detail : ""),
                        e);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Failed to sync user update to Keycloak", e);
        } catch (jakarta.ws.rs.ProcessingException e) {
            rollbackKeycloakUpdates(updatedRealms);
            log.error("Could not reach Keycloak while syncing user update for '{}'", savedUser.getUsername(), e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Failed to sync user update to Keycloak", e);
        } catch (ResponseStatusException e) {
            rollbackKeycloakUpdates(updatedRealms);
            throw e;
        } catch (Exception e) {
            log.warn("Unexpected error syncing user '{}' to Keycloak: {}", savedUser.getUsername(), e.getMessage(), e);
        }
    }

    private void syncUserInTargetRealm(String targetRealm,
                                       String previousUsername,
                                       User savedUser,
                                       boolean emailChanged,
                                       List<RealmUserRollback> updatedRealms) {
        Keycloak targetClient = getKeycloakAdminClient(targetRealm);
        if (targetClient == null) {
            return;
        }
        UsersResource targetUsersResource;
        UserRepresentation targetUser;
        try {
            targetUsersResource = targetClient.realm(targetRealm).users();
            targetUser = findUserByUsername(targetUsersResource, previousUsername);
            if (targetUser == null && !Objects.equals(previousUsername, savedUser.getUsername())) {
                targetUser = findUserByUsername(targetUsersResource, savedUser.getUsername());
            }
        } catch (Exception e) {
            log.warn("Could not query cross-realm '{}' while syncing user '{}': {}", targetRealm, savedUser.getUsername(), e.getMessage());
            return;
        }

        if (targetUser == null || targetUser.getId() == null) {
            return;
        }

        UserRepresentation snapshot = copyIdentityFields(targetUser);
        applyIdentityFields(targetUser, savedUser, emailChanged);
        try {
            targetUsersResource.get(targetUser.getId()).update(targetUser);
            updatedRealms.add(new RealmUserRollback(targetRealm, targetUser.getId(), snapshot));
            log.info("Synced user '{}' updates to cross-realm '{}'", savedUser.getUsername(), targetRealm);
        } catch (WebApplicationException e) {
            int status = e.getResponse() != null ? e.getResponse().getStatus() : 502;
            String detail = extractKeycloakError(e);
            log.error("Failed to sync user '{}' to cross-realm '{}'. Status: {}, Detail: {}",
                    savedUser.getUsername(), targetRealm, status, detail, e);
            if (status == 409) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Username or email already exists in cross-realm '" + targetRealm + "'", e);
            }
            if (status == 400) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Keycloak rejected user update in cross-realm '" + targetRealm
                                + "' (if changing username, ensure 'Edit username' is enabled in that realm)"
                                + (detail != null ? ": " + detail : ""),
                        e);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Failed to sync user update to cross-realm '" + targetRealm + "'", e);
        }
    }

    private void rollbackKeycloakUpdates(List<RealmUserRollback> updatedRealms) {
        for (int i = updatedRealms.size() - 1; i >= 0; i--) {
            RealmUserRollback entry = updatedRealms.get(i);
            try {
                Keycloak client = getKeycloakAdminClient(entry.realm());
                if (client == null) continue;
                UserResource resource = client.realm(entry.realm()).users().get(entry.kcUserId());
                UserRepresentation current = resource.toRepresentation();
                if (current != null) {
                    current.setUsername(entry.previousState().getUsername());
                    current.setEmail(entry.previousState().getEmail() != null ? entry.previousState().getEmail() : "");
                    current.setFirstName(entry.previousState().getFirstName() != null ? entry.previousState().getFirstName() : "");
                    current.setLastName(entry.previousState().getLastName() != null ? entry.previousState().getLastName() : "");
                    current.setEmailVerified(entry.previousState().isEmailVerified());
                    resource.update(current);
                }
            } catch (Exception rollbackEx) {
                log.warn("Failed to roll back Keycloak user update in realm '{}': {}", entry.realm(), rollbackEx.getMessage());
            }
        }
    }

    private Set<String> discoverCrossRealms(String localRealm) {
        Set<String> crossRealms = new LinkedHashSet<>();

        // 1. Realms configured on linked applications
        List<Application> apps = applicationRepository.findAll();
        if (apps != null) {
            for (Application app : apps) {
                String appRealm = normalizeBlank(app.getRealm());
                if (appRealm != null && !appRealm.equalsIgnoreCase(localRealm) && !"master".equalsIgnoreCase(appRealm)) {
                    crossRealms.add(appRealm);
                }
            }
        }

        // 2. Realms configured as OIDC Identity Providers on the local realm (same Keycloak server)
        try {
            IdentityProvidersResource idpResource = keycloakAdminClient.realm(localRealm).identityProviders();
            if (idpResource != null) {
                List<IdentityProviderRepresentation> idps = idpResource.findAll();
                if (idps != null) {
                    String serverUrl = properties.getKeycloak().getCrossRealm() != null
                            && properties.getKeycloak().getCrossRealm().getServerUrl() != null
                            ? properties.getKeycloak().getCrossRealm().getServerUrl()
                            : properties.getKeycloak().getAdmin().getServerUrl();
                    for (IdentityProviderRepresentation idp : idps) {
                        if (idp.getConfig() == null) continue;
                        String issuer = idp.getConfig().get("issuer");
                        if (issuer == null || issuer.isBlank()) continue;
                        if (serverUrl != null && !serverUrl.isBlank() && !issuer.startsWith(serverUrl.replaceAll("/+$", ""))) {
                            continue;
                        }
                        Matcher matcher = REALM_FROM_ISSUER_PATTERN.matcher(issuer);
                        if (matcher.find()) {
                            String idpRealm = matcher.group(1);
                            if (!idpRealm.equalsIgnoreCase(localRealm) && !"master".equalsIgnoreCase(idpRealm)) {
                                crossRealms.add(idpRealm);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Could not inspect local realm identity providers for cross-realm discovery: {}", e.getMessage());
        }

        return crossRealms;
    }

    private UserRepresentation findUserByUsername(UsersResource usersResource, String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        List<UserRepresentation> exactMatches = usersResource.search(username, true);
        if (exactMatches != null) {
            Optional<UserRepresentation> match = exactMatches.stream()
                    .filter(u -> username.equalsIgnoreCase(u.getUsername()))
                    .findFirst();
            if (match.isPresent()) {
                return match.get();
            }
        }
        List<UserRepresentation> fallbackMatches = usersResource.search(username);
        if (fallbackMatches != null) {
            return fallbackMatches.stream()
                    .filter(u -> username.equalsIgnoreCase(u.getUsername()))
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    private UserRepresentation copyIdentityFields(UserRepresentation source) {
        UserRepresentation copy = new UserRepresentation();
        copy.setUsername(source.getUsername());
        copy.setEmail(source.getEmail());
        copy.setFirstName(source.getFirstName());
        copy.setLastName(source.getLastName());
        copy.setEmailVerified(source.isEmailVerified());
        return copy;
    }

    private void applyIdentityFields(UserRepresentation kcUser, User savedUser, boolean emailChanged) {
        kcUser.setUsername(savedUser.getUsername());
        // Pass empty string instead of null so Jackson NON_NULL serialization still sends the key to clear attributes in Keycloak
        kcUser.setFirstName(savedUser.getFirstName() != null ? savedUser.getFirstName() : "");
        kcUser.setLastName(savedUser.getLastName() != null ? savedUser.getLastName() : "");
        if (emailChanged) {
            kcUser.setEmail(savedUser.getEmail() != null ? savedUser.getEmail() : "");
            kcUser.setEmailVerified(savedUser.getEmail() != null);
        }
    }

    private String extractKeycloakError(WebApplicationException e) {
        try {
            if (e.getResponse() != null && e.getResponse().hasEntity()) {
                return e.getResponse().readEntity(String.class);
            }
        } catch (Exception ignored) {
            // Ignore entity read errors
        }
        return null;
    }

    public void delete(Long id) {
        ReentrantLock lock = lockForUser(id);
        lock.lock();
        try {
            User user = findById(id);

            // 1. Delete from Keycloak (treat 404 as already removed; fail on other errors so
            //    the remote account isn't orphaned and re-synced with credential-reset capability)
            if (user.getProviderUserId() != null && !user.getProviderUserId().isBlank()) {
                String realm = getRealm();
                try {
                    keycloakAdminClient.realm(realm).users().get(user.getProviderUserId()).remove();
                } catch (WebApplicationException e) {
                    int status = e.getResponse() != null ? e.getResponse().getStatus() : 502;
                    if (status == 404) {
                        log.info("User '{}' already absent in Keycloak; proceeding with local deletion", user.getUsername());
                    } else {
                        log.error("Failed to remove user '{}' from Keycloak (status {}): {}",
                                user.getUsername(), status, extractKeycloakError(e), e);
                        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                                "Failed to remove user from Keycloak", e);
                    }
                } catch (jakarta.ws.rs.ProcessingException e) {
                    log.error("Could not reach Keycloak to remove user '{}'", user.getUsername(), e);
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                            "Failed to remove user from Keycloak", e);
                }
            }

            // 2. Delete from local DB
            userRepository.delete(user);
        } finally {
            lock.unlock();
        }
    }

    public Page<org.friesoft.porturl.dto.User> findAll(Pageable pageable, String q) {
        List<User> allUsers = userRepository.findAll(pageable.getSort());
        String needle = q != null ? q.trim().toLowerCase() : "";
        List<org.friesoft.porturl.dto.User> filteredUsers = allUsers.stream()
                .filter(user -> matchesSearchQuery(user, needle))
                .map(this::mapToDto)
                .collect(Collectors.toList());

        int start = (int) pageable.getOffset();
        int end = Math.min((start + pageable.getPageSize()), filteredUsers.size());

        if (start > filteredUsers.size()) {
            return new PageImpl<>(List.of(), pageable, filteredUsers.size());
        }

        return new PageImpl<>(filteredUsers.subList(start, end), pageable, filteredUsers.size());
    }

    private boolean matchesSearchQuery(User user, String needle) {
        if (needle.isEmpty()) {
            return true;
        }
        if (user.getEmail() != null && user.getEmail().toLowerCase().contains(needle)) {
            return true;
        }
        if (user.getUsername() != null && user.getUsername().toLowerCase().contains(needle)) {
            return true;
        }
        if (user.getFirstName() != null && user.getFirstName().toLowerCase().contains(needle)) {
            return true;
        }
        if (user.getLastName() != null && user.getLastName().toLowerCase().contains(needle)) {
            return true;
        }
        String fullName = ((user.getFirstName() != null ? user.getFirstName() : "") + " "
                + (user.getLastName() != null ? user.getLastName() : "")).trim().toLowerCase();
        return !fullName.isEmpty() && fullName.contains(needle);
    }

    public org.friesoft.porturl.dto.User mapToDto(User user) {
        return toDto(user);
    }

    public static org.friesoft.porturl.dto.User toDto(User user) {
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setFirstName(user.getFirstName());
        dto.setLastName(user.getLastName());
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
                                if (r.equalsIgnoreCase(realm)
                                        && user.getProviderUserId() != null
                                        && !user.getProviderUserId().isBlank()) {
                                    return user.getProviderUserId();
                                }
                                var targetUsersResource = getKeycloakAdminClient(r).realm(r).users();
                                List<org.keycloak.representations.idm.UserRepresentation> exactUsers = targetUsersResource.search(username, true);
                                if (exactUsers != null) {
                                    Optional<String> exactId = exactUsers.stream()
                                            .filter(u -> u.getUsername().equalsIgnoreCase(username))
                                            .map(org.keycloak.representations.idm.UserRepresentation::getId)
                                            .findFirst();
                                    if (exactId.isPresent()) {
                                        return exactId.get();
                                    }
                                }
                                List<org.keycloak.representations.idm.UserRepresentation> users = targetUsersResource.search(username);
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
