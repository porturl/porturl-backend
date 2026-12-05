package org.friesoft.porturl.service;

import org.friesoft.porturl.entities.Application;
import org.friesoft.porturl.entities.Category;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.ApplicationCategoryLinkRepository;
import org.friesoft.porturl.repositories.CategoryRepository;
import org.friesoft.porturl.repositories.UserApplicationPlacementRepository;
import org.friesoft.porturl.repositories.UserCategoryPreferenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private ApplicationCategoryLinkRepository linkRepository;
    @Mock
    private UserCategoryPreferenceRepository preferenceRepository;
    @Mock
    private UserApplicationPlacementRepository placementRepository;
    @Mock
    private ApplicationService applicationService;
    @Mock
    private UserLayoutService userLayoutService;
    @Mock
    private UserService userService;

    private CategoryService categoryService;

    @BeforeEach
    void setUp() {
        categoryService = new CategoryService(
                categoryRepository,
                linkRepository,
                preferenceRepository,
                placementRepository,
                applicationService,
                userLayoutService,
                userService);
    }

    @Test
    void getVisibleCategories_asAdmin_returnsAll() {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("Admin Only");
        cat.setApplicationSortMode(Category.SortMode.ALPHABETICAL);

        when(userLayoutService.isCurrentUserAdmin()).thenReturn(true);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.empty());
        when(userLayoutService.resolveAccessibleCategories(Optional.empty()))
                .thenReturn(List.of(new UserLayoutService.EffectiveCategory(cat, 0, Category.SortMode.ALPHABETICAL)));
        org.friesoft.porturl.dto.Category dto = new org.friesoft.porturl.dto.Category();
        dto.setId(1L);
        dto.setName("Admin Only");
        when(userLayoutService.mapToEffectiveDto(cat, 0, Category.SortMode.ALPHABETICAL)).thenReturn(dto);

        var result = categoryService.getVisibleCategories(PageRequest.of(0, 10), Collections.emptyMap());

        assertEquals(1, result.getTotalElements());
        assertEquals("Admin Only", result.getContent().get(0).getName());
    }

    @Test
    void getVisibleCategories_asUser_returnsPopulatedGlobalAndAllPersonal() {
        User user = new User();
        user.setId(5L);

        Category populatedGlobal = new Category();
        populatedGlobal.setId(1L);
        populatedGlobal.setName("Populated");
        populatedGlobal.setApplicationSortMode(Category.SortMode.ALPHABETICAL);

        Category emptyGlobal = new Category();
        emptyGlobal.setId(2L);
        emptyGlobal.setName("Empty Global");
        emptyGlobal.setApplicationSortMode(Category.SortMode.ALPHABETICAL);

        Category emptyPersonal = new Category();
        emptyPersonal.setId(3L);
        emptyPersonal.setName("My Favorites");
        emptyPersonal.setOwner(user);
        emptyPersonal.setApplicationSortMode(Category.SortMode.CUSTOM);

        Application app = new Application();
        app.setId(10L);

        when(userLayoutService.isCurrentUserAdmin()).thenReturn(false);
        when(userService.findCurrentUserOptional()).thenReturn(Optional.of(user));
        when(userLayoutService.resolveAccessibleCategories(Optional.of(user))).thenReturn(List.of(
                new UserLayoutService.EffectiveCategory(populatedGlobal, 0, Category.SortMode.ALPHABETICAL),
                new UserLayoutService.EffectiveCategory(emptyGlobal, 1, Category.SortMode.ALPHABETICAL),
                new UserLayoutService.EffectiveCategory(emptyPersonal, 2, Category.SortMode.CUSTOM)
        ));
        when(userLayoutService.getVisibleApplicationEntities()).thenReturn(List.of(app));
        when(userLayoutService.resolveEffectiveApplicationsByCategory(eq(Optional.of(user)), eq(List.of(app)), any()))
                .thenReturn(Map.of(1L, List.of(app)));

        org.friesoft.porturl.dto.Category d1 = new org.friesoft.porturl.dto.Category().id(1L).name("Populated");
        org.friesoft.porturl.dto.Category d3 = new org.friesoft.porturl.dto.Category().id(3L).name("My Favorites").isPersonal(true);
        when(userLayoutService.mapToEffectiveDto(populatedGlobal, 0, Category.SortMode.ALPHABETICAL)).thenReturn(d1);
        when(userLayoutService.mapToEffectiveDto(emptyPersonal, 2, Category.SortMode.CUSTOM)).thenReturn(d3);

        var result = categoryService.getVisibleCategories(PageRequest.of(0, 10), Collections.emptyMap());

        assertEquals(2, result.getTotalElements());
        assertEquals("Populated", result.getContent().get(0).getName());
        assertEquals("My Favorites", result.getContent().get(1).getName());
    }

    @Test
    void reorderApplicationsInCategory_delegatesToUserLayoutService() {
        org.friesoft.porturl.dto.Category updated = new org.friesoft.porturl.dto.Category();
        updated.setId(1L);
        updated.setApplicationSortMode(org.friesoft.porturl.dto.Category.ApplicationSortModeEnum.CUSTOM);
        when(userLayoutService.reorderApplicationsInCategoryForCurrentUser(1L, List.of(20L, 10L))).thenReturn(updated);

        var result = categoryService.reorderApplicationsInCategory(1L, List.of(20L, 10L));

        assertEquals(org.friesoft.porturl.dto.Category.ApplicationSortModeEnum.CUSTOM, result.getApplicationSortMode());
        verify(userLayoutService).reorderApplicationsInCategoryForCurrentUser(1L, List.of(20L, 10L));
    }

    @Test
    void mapToDto_succeeds() {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("Test");
        cat.setSortOrder(5);
        cat.setApplicationSortMode(Category.SortMode.CUSTOM);
        cat.setDescription("Desc");

        var dto = categoryService.mapToDto(cat);

        assertEquals(1L, dto.getId());
        assertEquals("Test", dto.getName());
        assertEquals(5, dto.getSortOrder());
        assertEquals("Desc", dto.getDescription());
        assertEquals(false, dto.getIsPersonal());
        assertEquals(org.friesoft.porturl.dto.Category.ApplicationSortModeEnum.CUSTOM, dto.getApplicationSortMode());
    }
}
