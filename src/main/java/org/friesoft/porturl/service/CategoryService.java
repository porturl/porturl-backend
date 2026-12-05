package org.friesoft.porturl.service;

import org.friesoft.porturl.dto.CategoryReorderRequest;
import org.friesoft.porturl.entities.Application;
import org.friesoft.porturl.entities.Category;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.entities.UserCategoryPreference;
import org.friesoft.porturl.repositories.ApplicationCategoryLinkRepository;
import org.friesoft.porturl.repositories.CategoryRepository;
import org.friesoft.porturl.repositories.UserApplicationPlacementRepository;
import org.friesoft.porturl.repositories.UserCategoryPreferenceRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ApplicationCategoryLinkRepository linkRepository;
    private final UserCategoryPreferenceRepository preferenceRepository;
    private final UserApplicationPlacementRepository placementRepository;
    private final ApplicationService applicationService;
    private final UserLayoutService userLayoutService;
    private final UserService userService;

    public CategoryService(
            CategoryRepository categoryRepository,
            ApplicationCategoryLinkRepository linkRepository,
            UserCategoryPreferenceRepository preferenceRepository,
            UserApplicationPlacementRepository placementRepository,
            ApplicationService applicationService,
            UserLayoutService userLayoutService,
            UserService userService) {
        this.categoryRepository = categoryRepository;
        this.linkRepository = linkRepository;
        this.preferenceRepository = preferenceRepository;
        this.placementRepository = placementRepository;
        this.applicationService = applicationService;
        this.userLayoutService = userLayoutService;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public Page<org.friesoft.porturl.dto.Category> getVisibleCategories(Pageable pageable, Map<String, Object> filter) {
        return getVisibleCategories(pageable, filter, false);
    }

    @Transactional(readOnly = true)
    public Page<org.friesoft.porturl.dto.Category> getVisibleCategories(Pageable pageable, Map<String, Object> filter, boolean includeEmpty) {
        String q = null;
        List<Long> ids = null;

        if (filter.containsKey("filter")) {
            q = filter.get("filter").toString();
        } else if (filter.containsKey("q")) {
            q = filter.get("q").toString();
        }

        if (filter.containsKey("id")) {
            Object idVal = filter.get("id");
            if (idVal instanceof List) {
                ids = ((List<?>) idVal).stream()
                        .map(o -> {
                            if (o instanceof Map) {
                                return Long.valueOf(((Map<?, ?>) o).get("id").toString());
                            }
                            String s = o.toString();
                            if (s.startsWith("{") && s.contains("id=")) {
                                try {
                                    String[] parts = s.substring(1, s.length() - 1).split(",");
                                    for (String part : parts) {
                                        String[] pair = part.trim().split("=");
                                        if (pair[0].equals("id")) {
                                            return Long.valueOf(pair[1]);
                                        }
                                    }
                                } catch (Exception e) {
                                    // Fallback
                                }
                            }
                            return Long.valueOf(s);
                        })
                        .collect(Collectors.toList());
            } else if (idVal instanceof Map) {
                ids = List.of(Long.valueOf(((Map<?, ?>) idVal).get("id").toString()));
            } else {
                ids = List.of(Long.valueOf(idVal.toString()));
            }
        }

        final String query = q;
        final List<Long> filterIds = ids;

        boolean isAdmin = userLayoutService.isCurrentUserAdmin();
        Optional<User> currentUser = userService.findCurrentUserOptional();

        List<UserLayoutService.EffectiveCategory> accessible = userLayoutService.resolveAccessibleCategories(currentUser);

        Set<Long> populatedCategoryIds;
        if (isAdmin || includeEmpty) {
            populatedCategoryIds = null;
        } else {
            List<Application> visibleApps = userLayoutService.getVisibleApplicationEntities();
            Map<Long, Category.SortMode> modeMap = accessible.stream()
                    .collect(Collectors.toMap(ec -> ec.category().getId(), UserLayoutService.EffectiveCategory::sortMode));
            Map<Long, List<Application>> appsByCat = userLayoutService.resolveEffectiveApplicationsByCategory(
                    currentUser, visibleApps, modeMap);
            populatedCategoryIds = appsByCat.entrySet().stream()
                    .filter(e -> !e.getValue().isEmpty())
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toSet());
        }

        List<org.friesoft.porturl.dto.Category> filteredCategoryDtos = accessible.stream()
                .filter(ec -> {
                    Category cat = ec.category();
                    // Personal categories are always visible to their owner (even when empty)
                    boolean visibleByPopulation = cat.isPersonal()
                            || populatedCategoryIds == null
                            || populatedCategoryIds.contains(cat.getId());
                    if (!visibleByPopulation) {
                        return false;
                    }
                    boolean matchesId = filterIds == null || filterIds.contains(cat.getId());
                    boolean matchesQuery = query == null || query.isEmpty()
                            || (cat.getName() != null && cat.getName().toLowerCase().contains(query.toLowerCase()));
                    return matchesId && matchesQuery;
                })
                .map(ec -> userLayoutService.mapToEffectiveDto(ec.category(), ec.sortOrder(), ec.sortMode()))
                .collect(Collectors.toList());

        int start = (int) pageable.getOffset();
        int end = (int) Math.min((pageable.getOffset() + pageable.getPageSize()), filteredCategoryDtos.size());

        if (start > filteredCategoryDtos.size()) {
            return new PageImpl<>(List.of(), pageable, filteredCategoryDtos.size());
        }

        return new PageImpl<>(filteredCategoryDtos.subList(start, end), pageable, filteredCategoryDtos.size());
    }

    @Transactional(readOnly = true)
    public org.friesoft.porturl.dto.Category findCategoryByIdForCurrentUser(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        Optional<User> currentUser = userService.findCurrentUserOptional();
        if (!userLayoutService.canUserAccessCategory(category, currentUser)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this category");
        }
        Category.SortMode mode = userLayoutService.getEffectiveSortMode(category, currentUser);
        int sortOrder = category.getSortOrder() != null ? category.getSortOrder() : 0;
        if (currentUser.isPresent()) {
            Optional<UserCategoryPreference> pref = preferenceRepository.findByIdUserIdAndIdCategoryId(
                    currentUser.get().getId(), category.getId());
            if (pref.isPresent()) {
                sortOrder = pref.get().getSortOrder();
            }
        }
        return userLayoutService.mapToEffectiveDto(category, sortOrder, mode);
    }

    @Transactional
    public org.friesoft.porturl.dto.Category createCategoryForCurrentUser(org.friesoft.porturl.dto.Category categoryDto) {
        boolean isAdmin = userLayoutService.isCurrentUserAdmin();
        boolean createPersonal = !isAdmin || Boolean.TRUE.equals(categoryDto.getIsPersonal());

        User owner = createPersonal ? userService.getOrProvisionCurrentUser() : null;

        // Check duplicate name within scope
        if (createPersonal) {
            if (categoryRepository.findByNameAndOwnerId(categoryDto.getName(), owner.getId()).isPresent()) {
                throw new DataIntegrityViolationException("Personal category with this name already exists");
            }
        } else {
            if (categoryRepository.findByNameAndOwnerIsNull(categoryDto.getName()).isPresent()) {
                throw new DataIntegrityViolationException("Global category with this name already exists");
            }
        }

        Category category = new Category();
        category.setName(categoryDto.getName());
        category.setOwner(owner);

        if (categoryDto.getSortOrder() != null) {
            category.setSortOrder(categoryDto.getSortOrder());
        } else {
            Integer maxOrder = createPersonal
                    ? categoryRepository.findMaxPersonalSortOrder(owner.getId())
                    : categoryRepository.findMaxGlobalSortOrder();
            category.setSortOrder(maxOrder != null ? maxOrder + 1 : 0);
        }

        if (categoryDto.getApplicationSortMode() != null) {
            category.setApplicationSortMode(Category.SortMode.valueOf(categoryDto.getApplicationSortMode().getValue()));
        }
        category.setDescription(categoryDto.getDescription());

        Category savedCategory = categoryRepository.saveAndFlush(category);

        // If creating a personal category and user already has category preferences, append it cleanly
        if (createPersonal && owner != null) {
            Integer maxPref = preferenceRepository.findMaxSortOrderByUserId(owner.getId());
            if (maxPref != null) {
                preferenceRepository.save(new UserCategoryPreference(owner, savedCategory, maxPref + 1, null));
            }
        }

        return mapToDto(savedCategory);
    }

    @Transactional
    public org.friesoft.porturl.dto.Category updateCategoryForCurrentUser(Long id, org.friesoft.porturl.dto.Category updatedCategoryDto) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        boolean isAdmin = userLayoutService.isCurrentUserAdmin();
        if (category.isPersonal()) {
            User currentUser = userService.getOrProvisionCurrentUser();
            if (!category.getOwner().getId().equals(currentUser.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to edit another user's category");
            }
        } else if (!isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role required to edit global categories");
        }

        Category.SortMode previousMode = category.getApplicationSortMode();
        category.setName(updatedCategoryDto.getName());
        if (updatedCategoryDto.getSortOrder() != null) {
            category.setSortOrder(updatedCategoryDto.getSortOrder());
        }
        category.setDescription(updatedCategoryDto.getDescription());

        Category.SortMode requestedMode = updatedCategoryDto.getApplicationSortMode() != null
                ? Category.SortMode.valueOf(updatedCategoryDto.getApplicationSortMode().getValue())
                : previousMode;

        if (!category.isPersonal()) {
            // If switching global category ALPHABETICAL -> CUSTOM, freeze alphabetical order first
            if (previousMode == Category.SortMode.ALPHABETICAL && requestedMode == Category.SortMode.CUSTOM) {
                applicationService.enforceGlobalApplicationSortOrder(category);
            }
            category.setApplicationSortMode(requestedMode);
            Category savedCategory = categoryRepository.saveAndFlush(category);
            if (requestedMode == Category.SortMode.ALPHABETICAL) {
                applicationService.enforceGlobalApplicationSortOrder(savedCategory);
            }
            return mapToDto(savedCategory);
        } else {
            Category savedCategory = categoryRepository.saveAndFlush(category);
            if (requestedMode != previousMode) {
                return userLayoutService.updateCategorySortModeForCurrentUser(savedCategory.getId(), requestedMode);
            }
            return mapToDto(savedCategory);
        }
    }

    @Transactional
    public void deleteCategoryForCurrentUser(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        boolean isAdmin = userLayoutService.isCurrentUserAdmin();
        if (category.isPersonal()) {
            User currentUser = userService.getOrProvisionCurrentUser();
            if (!category.getOwner().getId().equals(currentUser.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to delete another user's category");
            }
        } else if (!isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role required to delete global categories");
        }

        placementRepository.deleteByIdCategoryId(id);
        preferenceRepository.deleteByIdCategoryId(id);
        linkRepository.deleteByIdCategoryId(id);
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public List<org.friesoft.porturl.dto.Application> getApplicationsByCategory(Long categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        Optional<User> currentUser = userService.findCurrentUserOptional();
        if (!userLayoutService.canUserAccessCategory(category, currentUser)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this category");
        }

        List<Application> visibleApps = userLayoutService.getVisibleApplicationEntities();
        Category.SortMode effectiveMode = userLayoutService.getEffectiveSortMode(category, currentUser);

        Map<Long, List<Application>> byCategory = userLayoutService.resolveEffectiveApplicationsByCategory(
                currentUser, visibleApps, Map.of(categoryId, effectiveMode));
        List<Application> appsInCategory = byCategory.getOrDefault(categoryId, List.of());

        Map<Long, List<Category>> effectiveCatsByApp = userLayoutService.resolveEffectiveCategoriesByApp(
                currentUser, visibleApps);

        return appsInCategory.stream()
                .map(app -> applicationService.mapToDto(app, effectiveCatsByApp.getOrDefault(app.getId(), List.of())))
                .collect(Collectors.toList());
    }

    @Transactional
    public void reorderCategories(List<CategoryReorderRequest> requests) {
        userLayoutService.reorderCategoriesForCurrentUser(requests);
    }

    @Transactional
    public org.friesoft.porturl.dto.Category reorderApplicationsInCategory(Long categoryId, List<Long> applicationIds) {
        return userLayoutService.reorderApplicationsInCategoryForCurrentUser(categoryId, applicationIds);
    }

    @Transactional
    public org.friesoft.porturl.dto.Category updateCategorySortMode(Long categoryId, Category.SortMode sortMode) {
        return userLayoutService.updateCategorySortModeForCurrentUser(categoryId, sortMode);
    }

    @Transactional
    public void resetUserLayout() {
        userLayoutService.resetLayoutForCurrentUser();
    }

    public org.friesoft.porturl.dto.Category mapToDto(Category category) {
        org.friesoft.porturl.dto.Category dto = new org.friesoft.porturl.dto.Category();
        dto.setId(category.getId());
        dto.setName(category.getName());
        dto.setSortOrder(category.getSortOrder());
        dto.setApplicationSortMode(org.friesoft.porturl.dto.Category.ApplicationSortModeEnum.fromValue(category.getApplicationSortMode().name()));
        dto.setDescription(category.getDescription());
        dto.setIsPersonal(category.isPersonal());
        return dto;
    }
}
