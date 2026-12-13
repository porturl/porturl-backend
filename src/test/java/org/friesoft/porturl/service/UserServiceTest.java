package org.friesoft.porturl.service;

import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.ApplicationRepository;
import org.friesoft.porturl.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.UserRepresentation;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Page;
import org.springframework.security.core.GrantedAuthority;
import org.keycloak.representations.idm.RoleRepresentation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private Keycloak keycloakAdminClient;
    @Mock
    private Keycloak masterKeycloakAdminClient;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private PorturlProperties properties;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository,
                applicationRepository,
                keycloakAdminClient,
                masterKeycloakAdminClient,
                properties);
        lenient().when(properties.getKeycloak().getRealm()).thenReturn("test-realm");
        lenient().when(properties.getSecurity().isEnabled()).thenReturn(true);
    }

    private void mockSecurityContext(String name) {
        Authentication auth = mock(Authentication.class);
        SecurityContext ctx = mock(SecurityContext.class);
        when(ctx.getAuthentication()).thenReturn(auth);
        when(auth.getName()).thenReturn(name);
        SecurityContextHolder.setContext(ctx);
    }

    private void mockSecurityContextWithRoles(String name, List<String> roles) {
        Authentication auth = mock(Authentication.class);
        SecurityContext ctx = mock(SecurityContext.class);
        lenient().when(ctx.getAuthentication()).thenReturn(auth);
        lenient().when(auth.getName()).thenReturn(name);

        List<GrantedAuthority> authorities = roles.stream()
                .map(org.springframework.security.core.authority.SimpleGrantedAuthority::new)
                .collect(java.util.stream.Collectors.toList());

        lenient().doReturn(authorities).when(auth).getAuthorities();
        SecurityContextHolder.setContext(ctx);
    }

    @Test
    void getCurrentUser_returnsUser() {
        // Arrange
        mockSecurityContext("user-123");
        User user = new User();
        user.setProviderUserId("user-123");
        when(userRepository.findByProviderUserId("user-123")).thenReturn(Optional.of(user));

        // Act
        User result = userService.getCurrentUser();

        // Assert
        assertEquals("user-123", result.getProviderUserId());
    }

    @Test
    void getCurrentUser_throwsWhenNotAuthenticated() {
        // Arrange
        SecurityContextHolder.clearContext();

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.getCurrentUser());
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    @Test
    void save_createsUserInKeycloakAndDb() {
        // Arrange
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("newuser")
                .email("new@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);

        jakarta.ws.rs.core.Response response = mock(jakarta.ws.rs.core.Response.class);
        when(response.getStatus()).thenReturn(201);
        when(response.getLocation()).thenReturn(URI.create("http://keycloak/users/uuid-123"));
        when(usersResource.create(any(UserRepresentation.class))).thenReturn(response);

        org.keycloak.admin.client.resource.UserResource userResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(usersResource.get("uuid-123")).thenReturn(userResource);
        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setId("uuid-123");
        when(userResource.toRepresentation()).thenReturn(kcUser);

        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        // Act
        User result = userService.save(dto);

        // Assert
        assertNotNull(result);
        assertEquals("newuser", result.getUsername());
        assertEquals("uuid-123", result.getProviderUserId());
        verify(userRepository).save(any(User.class));
    }

    private PorturlProperties.Keycloak.PasswordSetupEmail enablePasswordSetupEmail() {
        PorturlProperties.Keycloak.PasswordSetupEmail config = new PorturlProperties.Keycloak.PasswordSetupEmail();
        config.setEnabled(true);
        when(properties.getKeycloak().getPasswordSetupEmail()).thenReturn(config);
        return config;
    }

    private org.keycloak.admin.client.resource.UserResource mockSuccessfulKeycloakCreate(UsersResource usersResource) {
        jakarta.ws.rs.core.Response response = mock(jakarta.ws.rs.core.Response.class);
        when(response.getStatus()).thenReturn(201);
        when(response.getLocation()).thenReturn(URI.create("http://keycloak/users/uuid-123"));

        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setId("uuid-123");
        when(usersResource.create(any(UserRepresentation.class))).thenAnswer(inv -> {
            UserRepresentation submitted = inv.getArgument(0);
            kcUser.setEmail(submitted.getEmail());
            return response;
        });

        org.keycloak.admin.client.resource.UserResource userResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(usersResource.get("uuid-123")).thenReturn(userResource);
        when(userResource.toRepresentation()).thenReturn(kcUser);
        return userResource;
    }

    @Test
    void save_sendsPasswordSetupEmailForNewUserWithEmail() {
        PorturlProperties.Keycloak.PasswordSetupEmail config = enablePasswordSetupEmail();
        config.setClientId("porturl-web");
        config.setRedirectUri("https://porturl.example.com");
        config.setLifespan(86400);

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("newuser")
                .email("new@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        userService.save(dto);

        org.mockito.ArgumentCaptor<UserRepresentation> captor = org.mockito.ArgumentCaptor.forClass(UserRepresentation.class);
        verify(usersResource).create(captor.capture());
        assertEquals(List.of("UPDATE_PASSWORD"), captor.getValue().getRequiredActions());
        verify(userResource).executeActionsEmail("porturl-web", "https://porturl.example.com", 86400,
                List.of("UPDATE_PASSWORD"));
    }

    @Test
    void save_skipsPasswordSetupEmailWithoutEmail() {
        enablePasswordSetupEmail();
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User().username("newuser");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        userService.save(dto);

        verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());
    }

    @Test
    void save_skipsPasswordSetupEmailWhenDisabled() {
        PorturlProperties.Keycloak.PasswordSetupEmail config = enablePasswordSetupEmail();
        config.setEnabled(false);
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("newuser")
                .email("new@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        userService.save(dto);

        verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());
    }

    @Test
    void save_stillCreatesUserWhenPasswordSetupEmailFails() {
        enablePasswordSetupEmail();
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("newuser")
                .email("new@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        doThrow(new jakarta.ws.rs.InternalServerErrorException("Failed to send execute actions email"))
                .when(userResource).executeActionsEmail(any(), any(), any(), any());
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        User result = userService.save(dto);

        assertEquals("uuid-123", result.getProviderUserId());
        verify(userRepository).save(any(User.class));
    }

    @Test
    void save_doesNotSendPasswordSetupEmailForExistingKeycloakUser() {
        enablePasswordSetupEmail();
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("existing")
                .email("existing@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);

        jakarta.ws.rs.core.Response response = mock(jakarta.ws.rs.core.Response.class);
        when(response.getStatus()).thenReturn(409);
        when(usersResource.create(any(UserRepresentation.class))).thenReturn(response);
        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setId("kc-existing");
        when(usersResource.search("existing", true)).thenReturn(List.of(kcUser));
        when(userRepository.save(any())).thenAnswer(i -> i.getArguments()[0]);

        userService.save(dto);

        verify(usersResource, never()).get(any());
    }

    private org.keycloak.admin.client.resource.UserResource mockKeycloakUserResource(String kcUserId, String kcEmail) {
        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource userResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        when(usersResource.get(kcUserId)).thenReturn(userResource);
        if (kcEmail != null) {
            UserRepresentation rep = new UserRepresentation();
            rep.setId(kcUserId);
            rep.setEmail(kcEmail);
            when(userResource.toRepresentation()).thenReturn(rep);
        }
        return userResource;
    }

    @Test
    void sendPasswordEmail_sendsViaKeycloakWhenEmailMatches() {
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setEmail("alice@example.com");
        user.setProviderUserId("kc-1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        org.keycloak.admin.client.resource.UserResource userResource = mockKeycloakUserResource("kc-1", "ALICE@example.com");

        userService.sendPasswordEmail(1L);

        verify(userResource).executeActionsEmail(any(), any(), any(), eq(List.of("UPDATE_PASSWORD")));
    }

    @Test
    void sendPasswordEmail_rejectsWhenKeycloakEmailDiffers() {
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setEmail("new@example.com");
        user.setProviderUserId("kc-1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        org.keycloak.admin.client.resource.UserResource userResource = mockKeycloakUserResource("kc-1", "old@example.com");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());
    }

    @Test
    void sendPasswordEmail_rejectsWhenKeycloakUserMissing() {
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setEmail("alice@example.com");
        user.setProviderUserId("kc-1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        org.keycloak.admin.client.resource.UserResource userResource = mockKeycloakUserResource("kc-1", null);
        when(userResource.toRepresentation()).thenReturn(null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());
    }

    @Test
    void sendPasswordEmail_rejectsUserWithoutEmail() {
        User user = new User();
        user.setId(1L);
        user.setProviderUserId("kc-1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(keycloakAdminClient);
    }

    @Test
    void sendPasswordEmail_rejectsUserWithoutKeycloakLink() {
        User user = new User();
        user.setId(1L);
        user.setEmail("alice@example.com");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void sendPasswordEmail_reportsKeycloakErrorsAndTransportFailure() {
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setEmail("alice@example.com");
        user.setProviderUserId("kc-1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        org.keycloak.admin.client.resource.UserResource userResource = mockKeycloakUserResource("kc-1", "alice@example.com");

        doThrow(new jakarta.ws.rs.InternalServerErrorException("Failed to send execute actions email"))
                .when(userResource).executeActionsEmail(any(), any(), any(), any());
        assertEquals(HttpStatus.BAD_GATEWAY,
                assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L)).getStatusCode());

        doThrow(new jakarta.ws.rs.NotFoundException("Missing"))
                .when(userResource).executeActionsEmail(any(), any(), any(), any());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L)).getStatusCode());

        doThrow(new jakarta.ws.rs.BadRequestException("Bad redirect"))
                .when(userResource).executeActionsEmail(any(), any(), any(), any());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L)).getStatusCode());

        doThrow(new jakarta.ws.rs.ProcessingException("Connection refused"))
                .when(userResource).executeActionsEmail(any(), any(), any(), any());
        assertEquals(HttpStatus.BAD_GATEWAY,
                assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L)).getStatusCode());
    }

    @Test
    void save_ignoresRedirectUriWithoutClientIdAndHandlesRuntimeError() {
        PorturlProperties.Keycloak.PasswordSetupEmail config = enablePasswordSetupEmail();
        config.setRedirectUri("https://porturl.example.com");

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("newuser")
                .email("new@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        doThrow(new jakarta.ws.rs.ProcessingException("Timeout"))
                .when(userResource).executeActionsEmail(isNull(), isNull(), isNull(), eq(List.of("UPDATE_PASSWORD")));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        User result = userService.save(dto);

        assertEquals("uuid-123", result.getProviderUserId());
        verify(userResource).executeActionsEmail(isNull(), isNull(), isNull(), eq(List.of("UPDATE_PASSWORD")));
    }

    @Test
    void update_throwsBadGatewayWhenKeycloakSyncThrowsProcessingException() {
        User existing = new User();
        existing.setId(1L);
        existing.setUsername("alice");
        existing.setEmail("old@example.com");
        existing.setProviderUserId("kc-1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        org.keycloak.admin.client.resource.UserResource userResource = mockKeycloakUserResource("kc-1", "old@example.com");
        doThrow(new jakarta.ws.rs.ProcessingException("Keycloak unreachable"))
                .when(userResource).update(any(UserRepresentation.class));

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("alice")
                .email("new@example.com");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.update(1L, dto));
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());
    }

    @Test
    void save_defersPasswordSetupEmailUntilTransactionCommits() {
        enablePasswordSetupEmail();
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("txuser")
                .email("tx@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            userService.save(dto);
            // Not sent before commit
            verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());

            // Sent once transaction commits
            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                    .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            verify(userResource).executeActionsEmail(any(), any(), any(), eq(List.of("UPDATE_PASSWORD")));
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
            org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void save_skipsPasswordSetupEmailWhenDisallowedByCaller() {
        enablePasswordSetupEmail();
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("imported")
                .email("imported@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        userService.save(dto, false);

        verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());
    }

    @Test
    void update_rejectsReassigningProviderUserId() {
        User existing = new User();
        existing.setId(1L);
        existing.setUsername("alice");
        existing.setEmail("alice@example.com");
        existing.setProviderUserId("kc-original");
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("alice")
                .email("alice@example.com")
                .providerUserId("kc-other");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.update(1L, dto));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void save_skipsPostCommitEmailWhenUserDeletedBeforeCommitCallback() {
        enablePasswordSetupEmail();
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("deleteduser")
                .email("del@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        when(userRepository.save(any(User.class))).thenAnswer(i -> {
            User u = i.getArgument(0);
            u.setId(42L);
            return u;
        });
        when(userRepository.findCurrentIdentityById(42L)).thenReturn(Optional.empty());

        userService.save(dto);

        verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());
    }

    @Test
    void sendPasswordEmail_forbiddenWhenSecurityDisabled() {
        when(properties.getSecurity().isEnabled()).thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.sendPasswordEmail(1L));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verifyNoInteractions(keycloakAdminClient);
    }

    @Test
    void save_skipsPasswordSetupEmailWhenSecurityDisabled() {
        enablePasswordSetupEmail();
        when(properties.getSecurity().isEnabled()).thenReturn(false);

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("newuser")
                .email("new@example.com");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        org.keycloak.admin.client.resource.UserResource userResource = mockSuccessfulKeycloakCreate(usersResource);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        userService.save(dto);

        verify(userResource, never()).executeActionsEmail(any(), any(), any(), any());
    }

    @Test
    void update_rejectsBindingProviderUserIdWhenUnlinked() {
        User existing = new User();
        existing.setId(1L);
        existing.setUsername("alice");
        existing.setEmail("alice@example.com");
        existing.setProviderUserId(null);
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("alice")
                .email("alice@example.com")
                .providerUserId("kc-unverified");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.update(1L, dto));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void delete_failsWhenKeycloakRemovalFails() {
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setProviderUserId("uuid-123");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        org.keycloak.admin.client.resource.UserResource kcUserResource = mockKeycloakUserResource("uuid-123", null);
        doThrow(new jakarta.ws.rs.InternalServerErrorException("KC down")).when(kcUserResource).remove();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.delete(1L));
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());
        verify(userRepository, never()).delete(any());
    }

    @Test
    void delete_proceedsLocallyWhenKeycloakReturnsNotFound() {
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setProviderUserId("uuid-123");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        org.keycloak.admin.client.resource.UserResource kcUserResource = mockKeycloakUserResource("uuid-123", null);
        doThrow(new jakarta.ws.rs.NotFoundException("Already gone")).when(kcUserResource).remove();

        userService.delete(1L);

        verify(userRepository).delete(user);
    }

    @Test
    void updateCurrentUser_nameEditPreservesKeycloakEmail() {
        mockSecurityContext("kc-1");
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setEmail("old-local@example.com");
        user.setFirstName("Old");
        user.setProviderUserId("kc-1");
        when(userRepository.findByProviderUserId("kc-1")).thenReturn(Optional.of(user));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        org.keycloak.admin.client.resource.UserResource kcUserResource = mockKeycloakUserResource("kc-1", "admin-updated@example.com");

        org.friesoft.porturl.dto.UserUpdateRequest request = new org.friesoft.porturl.dto.UserUpdateRequest();
        request.setFirstName("New");

        userService.updateCurrentUser(request);

        verify(userRepository).flush();
        verify(kcUserResource).update(argThat(rep ->
                "New".equals(rep.getFirstName())
                        && "admin-updated@example.com".equals(rep.getEmail())));
    }

    @Test
    void requireValidEmail_validatesPresenceAndFormat() {
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail(null));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("  "));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("foo"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice@"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice@example"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice@.example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice@example.com."));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice@example..com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail(".alice@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice.@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("al..ice@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice@exam ple.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice@exam\u00A0ple.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice\u00A0smith@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("alice smith@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("\"\"@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("\"unterminated@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("\"a\"b\"@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("\"a\\@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("\"a\u0000b\"@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("\"a\\\u0000\"@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("\"" + "a".repeat(50000) + "\"@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("a".repeat(65) + "@example.com"));
        assertThrows(ResponseStatusException.class, () -> UserService.requireValidEmail("ü".repeat(33) + "@example.com"));
        assertDoesNotThrow(() -> UserService.requireValidEmail(" alice@example.com "));
        assertDoesNotThrow(() -> UserService.requireValidEmail("alice.smith@sub.example.com"));
        assertDoesNotThrow(() -> UserService.requireValidEmail("müller@bücher.example"));
        assertDoesNotThrow(() -> UserService.requireValidEmail("\"alice smith\"@example.com"));
        assertDoesNotThrow(() -> UserService.requireValidEmail("\"alice \\\"the\\\" smith\"@example.com"));
    }

    @Test
    void delete_removesFromKeycloakAndDb() {
        // Arrange
        User user = new User();
        user.setId(1L);
        user.setProviderUserId("uuid-123");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource kcUserResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);

        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        when(usersResource.get("uuid-123")).thenReturn(kcUserResource);

        // Act
        userService.delete(1L);

        // Assert
        verify(kcUserResource).remove();
        verify(userRepository).delete(user);
    }

    @Test
    void save_handlesConflict() {
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User()
                .username("existing");

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);

        jakarta.ws.rs.core.Response response = mock(jakarta.ws.rs.core.Response.class);
        when(response.getStatus()).thenReturn(409);
        when(usersResource.create(any(UserRepresentation.class))).thenReturn(response);

        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setId("kc-existing");
        when(usersResource.search("existing", true)).thenReturn(List.of(kcUser));

        when(userRepository.save(any())).thenAnswer(i -> i.getArguments()[0]);

        User result = userService.save(dto);

        assertEquals("kc-existing", result.getProviderUserId());
    }

    @Test
    void save_throwsWhenKeycloakCreateFails() {
        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User();
        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);

        jakarta.ws.rs.core.Response response = mock(jakarta.ws.rs.core.Response.class);
        when(response.getStatus()).thenReturn(500);
        when(response.readEntity(String.class)).thenReturn("Internal Server Error");
        when(usersResource.create(any())).thenReturn(response);

        assertThrows(ResponseStatusException.class, () -> userService.save(dto));
    }

    @Test
    void updateCurrentUser_updatesAndSaves() {
        mockSecurityContext("user-123");
        User user = new User();
        user.setProviderUserId("user-123");
        when(userRepository.findByProviderUserId("user-123")).thenReturn(Optional.of(user));

        org.friesoft.porturl.dto.UserUpdateRequest request = new org.friesoft.porturl.dto.UserUpdateRequest();
        request.setImage("new-image");

        when(userRepository.save(any())).thenReturn(user);

        User result = userService.updateCurrentUser(request);

        assertEquals("new-image", result.getImage());
        verify(userRepository).save(user);
    }

    @Test
    void update_updatesLocalAndKeycloak() {
        User user = new User();
        user.setId(1L);
        user.setProviderUserId("kc-123");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource kcUserResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        when(usersResource.get("kc-123")).thenReturn(kcUserResource);
        when(kcUserResource.toRepresentation()).thenReturn(new UserRepresentation());

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User();
        dto.setUsername("new-username");
        dto.setEmail("new@test.com");
        dto.setFirstName("Jane");
        dto.setLastName("Doe");
        dto.setImage("avatar-1.png");

        User result = userService.update(1L, dto);

        assertEquals("new-username", result.getUsername());
        assertEquals("new@test.com", result.getEmail());
        assertEquals("Jane", result.getFirstName());
        assertEquals("Doe", result.getLastName());
        assertEquals("avatar-1.png", result.getImage());
        verify(kcUserResource).update(argThat(rep ->
                "new-username".equals(rep.getUsername())
                        && "new@test.com".equals(rep.getEmail())
                        && "Jane".equals(rep.getFirstName())
                        && "Doe".equals(rep.getLastName())
        ));
    }

    @Test
    void update_imageOnly_doesNotCallKeycloak() {
        User user = new User();
        user.setId(1L);
        user.setProviderUserId("kc-123");
        user.setUsername("alice");
        user.setEmail("alice@example.com");
        user.setFirstName("Alice");
        user.setLastName("Smith");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User();
        dto.setUsername("alice");
        dto.setEmail("alice@example.com");
        dto.setFirstName("Alice");
        dto.setLastName("Smith");
        dto.setImage("profile-pic.png");

        User result = userService.update(1L, dto);

        assertEquals("profile-pic.png", result.getImage());
        verifyNoInteractions(keycloakAdminClient, masterKeycloakAdminClient);
    }

    @Test
    void update_syncsUsernameEmailAndNamesToCrossRealm() {
        User user = new User();
        user.setId(1L);
        user.setProviderUserId("kc-local-1");
        user.setUsername("alice");
        user.setEmail("alice@old.com");
        user.setFirstName("Alice");
        user.setLastName("Old");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Local realm mocks
        RealmResource localRealmResource = mock(RealmResource.class);
        UsersResource localUsersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource localUserResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(localRealmResource);
        when(localRealmResource.users()).thenReturn(localUsersResource);
        when(localUsersResource.get("kc-local-1")).thenReturn(localUserResource);
        UserRepresentation localKcUser = new UserRepresentation();
        localKcUser.setId("kc-local-1");
        localKcUser.setUsername("alice");
        when(localUserResource.toRepresentation()).thenReturn(localKcUser);

        // Cross-realm app configured in "demo" realm
        org.friesoft.porturl.entities.Application crossApp = new org.friesoft.porturl.entities.Application();
        crossApp.setId(5L);
        crossApp.setRealm("demo");
        when(applicationRepository.findAll()).thenReturn(List.of(crossApp));

        // Cross-realm mocks
        RealmResource demoRealmResource = mock(RealmResource.class);
        UsersResource demoUsersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource demoUserResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(masterKeycloakAdminClient.realm("demo")).thenReturn(demoRealmResource);
        when(demoRealmResource.users()).thenReturn(demoUsersResource);

        UserRepresentation demoKcUser = new UserRepresentation();
        demoKcUser.setId("kc-demo-99");
        demoKcUser.setUsername("alice");
        demoKcUser.setEmail("alice@old.com");
        when(demoUsersResource.search("alice", true)).thenReturn(List.of(demoKcUser));
        when(demoUsersResource.get("kc-demo-99")).thenReturn(demoUserResource);

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User();
        dto.setUsername("alice2");
        dto.setEmail("alice@new.com");
        dto.setFirstName("Alicia");
        dto.setLastName("New");
        dto.setImage("local-only.png");

        User result = userService.update(1L, dto);

        assertEquals("alice2", result.getUsername());
        assertEquals("local-only.png", result.getImage());
        verify(localUserResource).update(argThat(rep ->
                "alice2".equals(rep.getUsername())
                        && "alice@new.com".equals(rep.getEmail())
                        && "Alicia".equals(rep.getFirstName())
                        && "New".equals(rep.getLastName())));
        verify(demoUserResource).update(argThat(rep ->
                "alice2".equals(rep.getUsername())
                        && "alice@new.com".equals(rep.getEmail())
                        && "Alicia".equals(rep.getFirstName())
                        && "New".equals(rep.getLastName())));
    }

    @Test
    void update_rollsBackLocalKeycloakWhenCrossRealmRejectsChange() {
        User user = new User();
        user.setId(1L);
        user.setProviderUserId("kc-local-1");
        user.setUsername("alice");
        user.setEmail("alice@old.com");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        RealmResource localRealmResource = mock(RealmResource.class);
        UsersResource localUsersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource localUserResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(keycloakAdminClient.realm("test-realm")).thenReturn(localRealmResource);
        when(localRealmResource.users()).thenReturn(localUsersResource);
        when(localUsersResource.get("kc-local-1")).thenReturn(localUserResource);
        UserRepresentation localKcUser = new UserRepresentation();
        localKcUser.setId("kc-local-1");
        localKcUser.setUsername("alice");
        localKcUser.setEmail("alice@old.com");
        when(localUserResource.toRepresentation()).thenReturn(localKcUser);

        org.friesoft.porturl.entities.Application crossApp = new org.friesoft.porturl.entities.Application();
        crossApp.setId(5L);
        crossApp.setRealm("demo");
        when(applicationRepository.findAll()).thenReturn(List.of(crossApp));

        RealmResource demoRealmResource = mock(RealmResource.class);
        UsersResource demoUsersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource demoUserResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        when(masterKeycloakAdminClient.realm("demo")).thenReturn(demoRealmResource);
        when(demoRealmResource.users()).thenReturn(demoUsersResource);

        UserRepresentation demoKcUser = new UserRepresentation();
        demoKcUser.setId("kc-demo-99");
        demoKcUser.setUsername("alice");
        when(demoUsersResource.search("alice", true)).thenReturn(List.of(demoKcUser));
        when(demoUsersResource.get("kc-demo-99")).thenReturn(demoUserResource);

        doThrow(new jakarta.ws.rs.WebApplicationException(409)).when(demoUserResource).update(any());

        org.friesoft.porturl.dto.User dto = new org.friesoft.porturl.dto.User();
        dto.setUsername("taken");
        dto.setEmail("alice@old.com");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.update(1L, dto));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        // Local realm updated once and then rolled back once
        verify(localUserResource, times(2)).update(any());
    }

    @Test
    void findAll_filtersAndPaginates() {
        User user1 = new User();
        user1.setId(1L);
        user1.setUsername("abc");
        user1.setEmail("test@abc.com");
        user1.setFirstName("Ada");
        user1.setLastName("Lovelace");

        User user2 = new User();
        user2.setId(2L);
        user2.setUsername("xyz");
        user2.setEmail("test@xyz.com");
        user2.setFirstName("Grace");
        user2.setLastName("Hopper");

        when(userRepository.findAll(any(Sort.class))).thenReturn(List.of(user1, user2));

        Page<org.friesoft.porturl.dto.User> result = userService.findAll(PageRequest.of(0, 10), "abc");

        assertEquals(1, result.getTotalElements());
        assertEquals("abc", result.getContent().get(0).getUsername());
        assertEquals("Ada", result.getContent().get(0).getFirstName());
        assertEquals("Lovelace", result.getContent().get(0).getLastName());

        Page<org.friesoft.porturl.dto.User> byName = userService.findAll(PageRequest.of(0, 10), "grace hopper");
        assertEquals(1, byName.getTotalElements());
        assertEquals("xyz", byName.getContent().get(0).getUsername());
    }

    @Test
    void getCurrentUserRoles_filtersInternal() {
        mockSecurityContextWithRoles("user-123", List.of("ROLE_USER", "offline_access", "default-roles-test"));

        java.util.Collection<? extends GrantedAuthority> roles = userService.getCurrentUserRoles();

        assertEquals(1, roles.size());
        assertEquals("ROLE_USER", roles.iterator().next().getAuthority());
    }

    @Test
    void getUserRoles_success() {
        User user = new User();
        user.setProviderUserId("kc-123");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource kcUserResource = mock(
                org.keycloak.admin.client.resource.UserResource.class);
        org.keycloak.admin.client.resource.RoleMappingResource roleMappingResource = mock(
                org.keycloak.admin.client.resource.RoleMappingResource.class);
        org.keycloak.admin.client.resource.RoleScopeResource roleScopeResource = mock(
                org.keycloak.admin.client.resource.RoleScopeResource.class);

        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        when(usersResource.get("kc-123")).thenReturn(kcUserResource);
        when(kcUserResource.roles()).thenReturn(roleMappingResource);
        when(roleMappingResource.realmLevel()).thenReturn(roleScopeResource);

        RoleRepresentation r1 = new RoleRepresentation();
        r1.setName("ROLE_USER");
        RoleRepresentation r2 = new RoleRepresentation();
        r2.setName("offline_access");

        when(roleScopeResource.listEffective()).thenReturn(List.of(r1, r2));

        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setUsername("testuser");
        when(kcUserResource.toRepresentation()).thenReturn(kcUser);

        when(applicationRepository.findAll()).thenReturn(List.of());

        List<String> roles = userService.getUserRoles(1L);

        assertEquals(1, roles.size());
        assertEquals("ROLE_USER", roles.get(0));
    }

    @Test
    void getUserRoles_withClientRoles_succeeds() {
        User user = new User();
        user.setId(1L);
        user.setProviderUserId("kc-123");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        org.keycloak.admin.client.resource.UserResource kcUserResource = mock(org.keycloak.admin.client.resource.UserResource.class);
        org.keycloak.admin.client.resource.RoleMappingResource roleMappingResource = mock(org.keycloak.admin.client.resource.RoleMappingResource.class);
        org.keycloak.admin.client.resource.RoleScopeResource roleScopeResource = mock(org.keycloak.admin.client.resource.RoleScopeResource.class);

        when(keycloakAdminClient.realm("test-realm")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        when(usersResource.get("kc-123")).thenReturn(kcUserResource);
        when(kcUserResource.roles()).thenReturn(roleMappingResource);
        when(roleMappingResource.realmLevel()).thenReturn(roleScopeResource);

        RoleRepresentation r1 = new RoleRepresentation();
        r1.setName("ROLE_USER");
        when(roleScopeResource.listEffective()).thenReturn(List.of(r1));

        UserRepresentation kcUser = new UserRepresentation();
        kcUser.setUsername("testuser");
        kcUser.setId("kc-123");
        when(kcUserResource.toRepresentation()).thenReturn(kcUser);

        org.friesoft.porturl.entities.Application app = new org.friesoft.porturl.entities.Application();
        app.setId(10L);
        app.setClientId("test-client");
        app.setRealm("test-realm");
        when(applicationRepository.findAll()).thenReturn(List.of(app));

        org.keycloak.admin.client.resource.ClientsResource clientsResource = mock(org.keycloak.admin.client.resource.ClientsResource.class);
        when(realmResource.clients()).thenReturn(clientsResource);
        
        org.keycloak.representations.idm.ClientRepresentation clientRep = new org.keycloak.representations.idm.ClientRepresentation();
        clientRep.setId("client-uuid-123");
        when(clientsResource.findByClientId("test-client")).thenReturn(List.of(clientRep));
        
        org.keycloak.admin.client.resource.RoleScopeResource clientRoleScope = mock(org.keycloak.admin.client.resource.RoleScopeResource.class);
        when(roleMappingResource.clientLevel("client-uuid-123")).thenReturn(clientRoleScope);
        
        RoleRepresentation clientRole = new RoleRepresentation();
        clientRole.setName("editor");
        when(clientRoleScope.listAll()).thenReturn(List.of(clientRole));

        List<String> roles = userService.getUserRoles(1L);

        assertEquals(2, roles.size());
        assertTrue(roles.contains("ROLE_USER"));
        assertTrue(roles.contains("APP_10_editor"));
    }
}
