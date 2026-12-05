package org.friesoft.porturl.service;

import org.friesoft.porturl.dto.CategoryReorderRequest;
import org.friesoft.porturl.dto.ExportData;
import org.friesoft.porturl.dto.MoveApplicationRequest;
import org.friesoft.porturl.entities.Application;
import org.friesoft.porturl.entities.ApplicationCategoryLink;
import org.friesoft.porturl.entities.Category;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real H2 + Flyway (V1..V14) integration tests verifying database constraints,
 * per-user reordering isolation, tag inheritance, auto ALPHABETICAL -> CUSTOM switching,
 * multi-category app placements, personal categories, layout reset, admin save-as-default,
 * and YAML export/sync roundtrip.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:porturl_reorder_test;DB_CLOSE_DELAY=-1",
        "porturl.storage.type=SQL",
        "porturl.keycloak.admin.server-url=http://localhost:9999",
        "porturl.keycloak.admin.realm=test",
        "porturl.keycloak.admin.client-id=test",
        "porturl.keycloak.admin.client-secret=test"
})
class ReorderingIntegrationTest {

    @Autowired
    private CategoryService categoryService;
    @Autowired
    private ApplicationService applicationService;
    @Autowired
    private UserLayoutService userLayoutService;
    @Autowired
    private AdminService adminService;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private ApplicationCategoryLinkRepository linkRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserCategoryPreferenceRepository preferenceRepository;
    @Autowired
    private UserApplicationPlacementRepository placementRepository;

    private User adminUser;
    private User alice;
    private User bob;
    private Category catInfra;
    private Category catMedia;
    private Application appAlpha;
    private Application appBeta;
    private Application appGamma;

    @BeforeEach
    void setUp() {
        placementRepository.deleteAll();
        preferenceRepository.deleteAll();
        linkRepository.deleteAll();
        categoryRepository.deleteAll();
        applicationRepository.deleteAll();
        userRepository.deleteAll();

        adminUser = new User();
        adminUser.setUsername("admin");
        adminUser.setProviderUserId("sub-admin");
        adminUser = userRepository.save(adminUser);

        alice = new User();
        alice.setUsername("alice");
        alice.setProviderUserId("sub-alice");
        alice = userRepository.save(alice);

        bob = new User();
        bob.setUsername("bob");
        bob.setProviderUserId("sub-bob");
        bob = userRepository.save(bob);

        catInfra = new Category();
        catInfra.setName("Infra");
        catInfra.setSortOrder(0);
        catInfra.setApplicationSortMode(Category.SortMode.ALPHABETICAL);
        catInfra = categoryRepository.save(catInfra);

        catMedia = new Category();
        catMedia.setName("Media");
        catMedia.setSortOrder(1);
        catMedia.setApplicationSortMode(Category.SortMode.CUSTOM);
        catMedia = categoryRepository.save(catMedia);

        appAlpha = new Application();
        appAlpha.setName("Alpha");
        appAlpha.setUrl("https://alpha.local");
        appAlpha = applicationRepository.save(appAlpha);

        appBeta = new Application();
        appBeta.setName("Beta");
        appBeta.setUrl("https://beta.local");
        appBeta = applicationRepository.save(appBeta);

        appGamma = new Application();
        appGamma.setName("Gamma");
        appGamma.setUrl("https://gamma.local");
        appGamma = applicationRepository.save(appGamma);

        // Global default tags: Infra has [Alpha, Beta, Gamma], Media has [Gamma]
        linkRepository.saveAll(List.of(
                new ApplicationCategoryLink(catInfra, appAlpha, 0),
                new ApplicationCategoryLink(catInfra, appBeta, 1),
                new ApplicationCategoryLink(catInfra, appGamma, 2),
                new ApplicationCategoryLink(catMedia, appGamma, 0)
        ));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user, String... authorities) {
        List<SimpleGrantedAuthority> granted = java.util.Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .toList();
        var ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(new UsernamePasswordAuthenticationToken(user.getProviderUserId(), "n/a", granted));
        SecurityContextHolder.setContext(ctx);
    }

    @Test
    void reorderApplicationsInCategory_swapsWithoutConstraintError_andAutoSwitchesToCustomPerUser() {
        // Alice has access to Alpha & Beta only (not Gamma)
        authenticateAs(alice, "ROLE_USER", "APP_ALPHA_ACCESS", "APP_BETA_ACCESS");

        // Initially ALPHABETICAL -> [Alpha, Beta]
        var initial = categoryService.getApplicationsByCategory(catInfra.getId());
        assertEquals(List.of("Alpha", "Beta"), initial.stream().map(org.friesoft.porturl.dto.Application::getName).toList());

        // Swap [Alpha, Beta] -> [Beta, Alpha] (previously crashed with DataIntegrityViolationException)
        var updatedCat = categoryService.reorderApplicationsInCategory(catInfra.getId(), List.of(appBeta.getId(), appAlpha.getId()));
        assertEquals(org.friesoft.porturl.dto.Category.ApplicationSortModeEnum.CUSTOM, updatedCat.getApplicationSortMode());

        // Reload as Alice: order persists as [Beta, Alpha]
        var afterAlice = categoryService.getApplicationsByCategory(catInfra.getId());
        assertEquals(List.of("Beta", "Alpha"), afterAlice.stream().map(org.friesoft.porturl.dto.Application::getName).toList());

        // Check as Admin: Gamma was NOT deleted, and global category is still ALPHABETICAL for others!
        authenticateAs(adminUser, "ROLE_ADMIN");
        var adminApps = categoryService.getApplicationsByCategory(catInfra.getId());
        assertEquals(List.of("Alpha", "Beta", "Gamma"), adminApps.stream().map(org.friesoft.porturl.dto.Application::getName).toList());
        var adminCat = categoryService.findCategoryByIdForCurrentUser(catInfra.getId());
        assertEquals(org.friesoft.porturl.dto.Category.ApplicationSortModeEnum.ALPHABETICAL, adminCat.getApplicationSortMode());
    }

    @Test
    void multiUserIsolation_differentUsersReorderCategoriesAndMoveAppsIndependently() {
        // Alice creates a personal category "Favorites" and moves Alpha into it
        authenticateAs(alice, "ROLE_USER", "APP_ALPHA_ACCESS", "APP_BETA_ACCESS");
        org.friesoft.porturl.dto.Category favReq = new org.friesoft.porturl.dto.Category();
        favReq.setName("Favorites");
        var aliceFav = categoryService.createCategoryForCurrentUser(favReq);
        assertEquals(true, aliceFav.getIsPersonal());

        MoveApplicationRequest moveReq = new MoveApplicationRequest();
        moveReq.setFromCategoryId(catInfra.getId());
        moveReq.setToCategoryId(aliceFav.getId());
        moveReq.setTargetIndex(0);
        applicationService.moveApplication(appAlpha.getId(), moveReq);

        // Alice puts Favorites before Infra
        categoryService.reorderCategories(List.of(
                new CategoryReorderRequest().id(aliceFav.getId()).sortOrder(0),
                new CategoryReorderRequest().id(catInfra.getId()).sortOrder(1)
        ));

        var aliceCats = categoryService.getVisibleCategories(PageRequest.of(0, 50), Map.of()).getContent();
        assertEquals(List.of("Favorites", "Infra"), aliceCats.stream().map(org.friesoft.porturl.dto.Category::getName).toList());
        assertEquals(List.of("Alpha"), categoryService.getApplicationsByCategory(aliceFav.getId()).stream().map(org.friesoft.porturl.dto.Application::getName).toList());
        assertEquals(List.of("Beta"), categoryService.getApplicationsByCategory(catInfra.getId()).stream().map(org.friesoft.porturl.dto.Application::getName).toList());

        // Bob cannot see Alice's personal category and still sees Alpha in Infra!
        authenticateAs(bob, "ROLE_USER", "APP_ALPHA_ACCESS", "APP_GAMMA_ACCESS");
        var bobCats = categoryService.getVisibleCategories(PageRequest.of(0, 50), Map.of()).getContent();
        assertEquals(List.of("Infra", "Media"), bobCats.stream().map(org.friesoft.porturl.dto.Category::getName).toList());
        assertEquals(List.of("Alpha", "Gamma"), categoryService.getApplicationsByCategory(catInfra.getId()).stream().map(org.friesoft.porturl.dto.Application::getName).toList());

        // Bob gets 403 trying to access Alice's personal category
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> categoryService.getApplicationsByCategory(aliceFav.getId()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void newAppTaggedByAdmin_automaticallyLandsInMatchingCategoryForUsersWithCustomLayouts() {
        // Alice customizes Alpha first
        authenticateAs(alice, "ROLE_USER", "APP_ALPHA_ACCESS", "APP_BETA_ACCESS", "APP_DELTA_ACCESS");
        categoryService.reorderApplicationsInCategory(catInfra.getId(), List.of(appBeta.getId(), appAlpha.getId()));

        // Admin adds brand-new app "Delta" tagged with Infra
        Application appDelta = new Application();
        appDelta.setName("Delta");
        appDelta.setUrl("https://delta.local");
        appDelta = applicationRepository.save(appDelta);
        linkRepository.save(new ApplicationCategoryLink(catInfra, appDelta, 3));

        // Alice automatically sees Delta in Infra after her customized [Beta, Alpha]
        var aliceInfra = categoryService.getApplicationsByCategory(catInfra.getId());
        assertEquals(List.of("Beta", "Alpha", "Delta"), aliceInfra.stream().map(org.friesoft.porturl.dto.Application::getName).toList());
    }

    @Test
    void multiCategoryPlacement_userCanPlaceAppInMultipleCategoriesAndResetToDefault() {
        authenticateAs(alice, "ROLE_USER", "APP_ALPHA_ACCESS", "APP_BETA_ACCESS");

        // Place Alpha in both Infra and Media
        applicationService.setApplicationCategories(appAlpha.getId(), List.of(catInfra.getId(), catMedia.getId()));

        assertTrue(categoryService.getApplicationsByCategory(catInfra.getId()).stream().anyMatch(a -> "Alpha".equals(a.getName())));
        assertTrue(categoryService.getApplicationsByCategory(catMedia.getId()).stream().anyMatch(a -> "Alpha".equals(a.getName())));

        // Reset Alice's layout -> Alpha returns to Infra only (global default)
        categoryService.resetUserLayout();
        assertTrue(categoryService.getApplicationsByCategory(catInfra.getId()).stream().anyMatch(a -> "Alpha".equals(a.getName())));
        assertFalse(categoryService.getApplicationsByCategory(catMedia.getId()).stream().anyMatch(a -> "Alpha".equals(a.getName())));
    }

    @Test
    void adminSaveAsGlobalDefault_pushesAdminOrderToUnmodifiedUsers_andYamlRoundtripPreservesOrder() {
        authenticateAs(adminUser, "ROLE_ADMIN");

        // Admin reorders categories: Media first, Infra second; and Infra apps: [Gamma, Beta, Alpha]
        categoryService.reorderCategories(List.of(
                new CategoryReorderRequest().id(catMedia.getId()).sortOrder(0),
                new CategoryReorderRequest().id(catInfra.getId()).sortOrder(1)
        ));
        categoryService.reorderApplicationsInCategory(catInfra.getId(), List.of(appGamma.getId(), appBeta.getId(), appAlpha.getId()));

        // Before save-as-default, Bob still sees original default order (Infra first, ALPHABETICAL)
        authenticateAs(bob, "ROLE_USER", "APP_ALPHA_ACCESS", "APP_BETA_ACCESS", "APP_GAMMA_ACCESS");
        assertEquals(List.of("Infra", "Media"),
                categoryService.getVisibleCategories(PageRequest.of(0, 50), Map.of()).getContent()
                        .stream().map(org.friesoft.porturl.dto.Category::getName).toList());

        // Admin saves layout as global default
        authenticateAs(adminUser, "ROLE_ADMIN");
        userLayoutService.saveCurrentAdminLayoutAsGlobalDefault();

        // Now Bob (who never customized) inherits the new global default order!
        authenticateAs(bob, "ROLE_USER", "APP_ALPHA_ACCESS", "APP_BETA_ACCESS", "APP_GAMMA_ACCESS");
        assertEquals(List.of("Media", "Infra"),
                categoryService.getVisibleCategories(PageRequest.of(0, 50), Map.of()).getContent()
                        .stream().map(org.friesoft.porturl.dto.Category::getName).toList());
        assertEquals(List.of("Gamma", "Beta", "Alpha"),
                categoryService.getApplicationsByCategory(catInfra.getId())
                        .stream().map(org.friesoft.porturl.dto.Application::getName).toList());

        // Verify YAML export captures exact custom app order on CategoryExport
        authenticateAs(adminUser, "ROLE_ADMIN");
        ExportData exported = adminService.exportData();
        var infraExport = exported.getCategories().stream()
                .filter(c -> "Infra".equals(c.getName()))
                .findFirst().orElseThrow();
        assertEquals(List.of("Gamma", "Beta", "Alpha"), infraExport.getApplications());
        assertEquals(org.friesoft.porturl.dto.CategoryExport.ApplicationSortModeEnum.CUSTOM, infraExport.getApplicationSortMode());
    }

    @Test
    void regularUserCannotEditOrDeleteGlobalCategories() {
        authenticateAs(alice, "ROLE_USER");
        org.friesoft.porturl.dto.Category edit = new org.friesoft.porturl.dto.Category().name("Hacked");

        ResponseStatusException editEx = assertThrows(ResponseStatusException.class,
                () -> categoryService.updateCategoryForCurrentUser(catInfra.getId(), edit));
        assertEquals(HttpStatus.FORBIDDEN, editEx.getStatusCode());

        ResponseStatusException delEx = assertThrows(ResponseStatusException.class,
                () -> categoryService.deleteCategoryForCurrentUser(catInfra.getId()));
        assertEquals(HttpStatus.FORBIDDEN, delEx.getStatusCode());
    }
}
