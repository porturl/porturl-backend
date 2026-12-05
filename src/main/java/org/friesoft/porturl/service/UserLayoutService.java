package org.friesoft.porturl.service;

import jakarta.persistence.EntityManager;
import org.friesoft.porturl.controller.exceptions.ApplicationNotFoundException;
import org.friesoft.porturl.dto.CategoryReorderRequest;
import org.friesoft.porturl.dto.MoveApplicationRequest;
import org.friesoft.porturl.entities.*;
import org.friesoft.porturl.repositories.*;
import org.friesoft.porturl.util.NaturalOrderComparator;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class UserLayoutService {

    private final CategoryRepository categoryRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationCategoryLinkRepository linkRepository;
    private final UserCategoryPreferenceRepository preferenceRepository;
    private final UserApplicationPlacementRepository placementRepository;
    private final UserService userService;
    private final EntityManager entityManager;

    public UserLayoutService(
            CategoryRepository categoryRepository,
            ApplicationRepository applicationRepository,
            ApplicationCategoryLinkRepository linkRepository,
            UserCategoryPreferenceRepository preferenceRepository,
            UserApplicationPlacementRepository placementRepository,
            UserService userService,
            EntityManager entityManager) {
        this.categoryRepository = categoryRepository;
        this.applicationRepository = applicationRepository;
        this.linkRepository = linkRepository;
        this.preferenceRepository = preferenceRepository;
        this.placementRepository = placementRepository;
        this.userService = userService;
        this.entityManager = entityManager;
    }

    public boolean isCurrentUserAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    public boolean canCurrentUserAccessApplication(Application app) {
        if (app == null) {
            return false;
        }
        if (isCurrentUserAdmin()) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        String accessRole = "APP_" + app.getName().toUpperCase().replaceAll("\\s+", "_") + "_ACCESS";
        return auth.getAuthorities().stream().anyMatch(a -> accessRole.equals(a.getAuthority()));
    }

    public boolean canUserAccessCategory(Category category, Optional<User> userOpt) {
        if (category.getOwner() == null) {
            return true;
        }
        return userOpt.isPresent() && category.getOwner().getId().equals(userOpt.get().getId());
    }

    public List<Application> getVisibleApplicationEntities() {
        return applicationRepository.findAll().stream()
                .filter(this::canCurrentUserAccessApplication)
                .collect(Collectors.toList());
    }

    public record EffectiveCategory(Category category, int sortOrder, Category.SortMode sortMode) {}

    private record AppPlacementEntry(Application app, boolean explicit, int sortOrder) {}

    /**
     * Resolves all accessible categories for the given user in effective order with effective sort mode.
     */
    public List<EffectiveCategory> resolveAccessibleCategories(Optional<User> userOpt) {
        List<Category> accessible = userOpt.isPresent()
                ? categoryRepository.findAccessibleByUser(userOpt.get().getId())
                : categoryRepository.findByOwnerIsNullOrderBySortOrderAscIdAsc();

        Map<Long, UserCategoryPreference> prefByCatId = userOpt
                .map(u -> preferenceRepository.findByUserIdOrderBySortOrderAsc(u.getId()).stream()
                        .collect(Collectors.toMap(p -> p.getId().getCategoryId(), p -> p, (a, b) -> a)))
                .orElse(Collections.emptyMap());

        List<Category> withPref = new ArrayList<>();
        List<Category> withoutPref = new ArrayList<>();
        for (Category cat : accessible) {
            if (prefByCatId.containsKey(cat.getId())) {
                withPref.add(cat);
            } else {
                withoutPref.add(cat);
            }
        }

        withPref.sort(Comparator
                .comparingInt((Category c) -> prefByCatId.get(c.getId()).getSortOrder())
                .thenComparingLong(Category::getId));

        withoutPref.sort(Comparator
                .comparingInt((Category c) -> c.getSortOrder() != null ? c.getSortOrder() : 0)
                .thenComparingLong(Category::getId));

        List<EffectiveCategory> result = new ArrayList<>(accessible.size());
        int idx = 0;
        for (Category c : withPref) {
            UserCategoryPreference pref = prefByCatId.get(c.getId());
            Category.SortMode mode = pref.getApplicationSortMode() != null
                    ? pref.getApplicationSortMode()
                    : c.getApplicationSortMode();
            result.add(new EffectiveCategory(c, idx++, mode));
        }
        for (Category c : withoutPref) {
            result.add(new EffectiveCategory(c, idx++, c.getApplicationSortMode()));
        }
        return result;
    }

    /**
     * Resolves effective placements: categoryId -> ordered list of visible applications for the user.
     * Apps with >= 1 row in user_application_placement use those placements exclusively;
     * untouched apps inherit global default tags from application_category_link.
     */
    public Map<Long, List<Application>> resolveEffectiveApplicationsByCategory(
            Optional<User> userOpt,
            List<Application> visibleApps,
            Map<Long, Category.SortMode> effectiveSortModeByCatId) {

        Map<Long, Application> visibleAppMap = visibleApps.stream()
                .collect(Collectors.toMap(Application::getId, a -> a, (a, b) -> a));

        List<UserApplicationPlacement> userPlacements = userOpt
                .map(u -> placementRepository.findByUserIdWithDetails(u.getId()))
                .orElse(Collections.emptyList());

        Set<Long> customizedAppIds = userPlacements.stream()
                .map(p -> p.getId().getApplicationId())
                .collect(Collectors.toSet());

        Map<Long, List<AppPlacementEntry>> byCategory = new HashMap<>();

        // 1. Add explicit user placements
        for (UserApplicationPlacement p : userPlacements) {
            Application app = visibleAppMap.get(p.getId().getApplicationId());
            if (app != null) {
                byCategory.computeIfAbsent(p.getId().getCategoryId(), k -> new ArrayList<>())
                        .add(new AppPlacementEntry(app, true, p.getSortOrder()));
            }
        }

        // 2. Add inherited global default tags for apps the user has not customized
        List<ApplicationCategoryLink> globalLinks = linkRepository.findAllWithCategoryAndApplication();
        for (ApplicationCategoryLink link : globalLinks) {
            Long appId = link.getId().getApplicationId();
            if (!customizedAppIds.contains(appId)) {
                Application app = visibleAppMap.get(appId);
                if (app != null) {
                    byCategory.computeIfAbsent(link.getId().getCategoryId(), k -> new ArrayList<>())
                            .add(new AppPlacementEntry(app, false, link.getSortOrder()));
                }
            }
        }

        NaturalOrderComparator naturalOrder = new NaturalOrderComparator();
        Map<Long, List<Application>> result = new HashMap<>();

        for (Map.Entry<Long, List<AppPlacementEntry>> entry : byCategory.entrySet()) {
            Long catId = entry.getKey();
            List<AppPlacementEntry> entries = entry.getValue();
            Category.SortMode mode = effectiveSortModeByCatId.getOrDefault(catId, Category.SortMode.ALPHABETICAL);

            if (mode == Category.SortMode.ALPHABETICAL) {
                entries.sort((a, b) -> {
                    String nameA = a.app().getName() != null ? a.app().getName() : "";
                    String nameB = b.app().getName() != null ? b.app().getName() : "";
                    int cmp = naturalOrder.compare(nameA, nameB);
                    return cmp != 0 ? cmp : Long.compare(a.app().getId(), b.app().getId());
                });
            } else {
                // Explicit user placements first (by user sort_order), then newly inherited apps (by global sort_order)
                entries.sort(Comparator
                        .comparing((AppPlacementEntry e) -> !e.explicit())
                        .thenComparingInt(AppPlacementEntry::sortOrder)
                        .thenComparingLong(e -> e.app().getId()));
            }

            // Deduplicate by app ID defensively
            LinkedHashMap<Long, Application> dedup = new LinkedHashMap<>();
            for (AppPlacementEntry e : entries) {
                dedup.putIfAbsent(e.app().getId(), e.app());
            }
            result.put(catId, new ArrayList<>(dedup.values()));
        }

        return result;
    }

    /**
     * Resolves effective categories for each visible app (used to populate Application.categories on dashboard reads).
     */
    public Map<Long, List<Category>> resolveEffectiveCategoriesByApp(
            Optional<User> userOpt,
            List<Application> visibleApps) {
        List<EffectiveCategory> accessible = resolveAccessibleCategories(userOpt);
        Map<Long, Category> catMap = accessible.stream()
                .collect(Collectors.toMap(ec -> ec.category().getId(), EffectiveCategory::category));
        Map<Long, Integer> catRank = new HashMap<>();
        for (int i = 0; i < accessible.size(); i++) {
            catRank.put(accessible.get(i).category().getId(), i);
        }
        Map<Long, Category.SortMode> modeMap = accessible.stream()
                .collect(Collectors.toMap(ec -> ec.category().getId(), EffectiveCategory::sortMode));

        Map<Long, List<Application>> byCat = resolveEffectiveApplicationsByCategory(userOpt, visibleApps, modeMap);
        Map<Long, List<Category>> byApp = new HashMap<>();
        for (Map.Entry<Long, List<Application>> entry : byCat.entrySet()) {
            Category cat = catMap.get(entry.getKey());
            if (cat == null) continue;
            for (Application app : entry.getValue()) {
                byApp.computeIfAbsent(app.getId(), k -> new ArrayList<>()).add(cat);
            }
        }
        byApp.values().forEach(list -> list.sort(Comparator.comparingInt(c -> catRank.getOrDefault(c.getId(), Integer.MAX_VALUE))));
        return byApp;
    }

    public Category.SortMode getEffectiveSortMode(Category category, Optional<User> userOpt) {
        if (userOpt.isPresent()) {
            Optional<UserCategoryPreference> pref = preferenceRepository.findByIdUserIdAndIdCategoryId(
                    userOpt.get().getId(), category.getId());
            if (pref.isPresent() && pref.get().getApplicationSortMode() != null) {
                return pref.get().getApplicationSortMode();
            }
        }
        return category.getApplicationSortMode();
    }

    public org.friesoft.porturl.dto.Category mapToEffectiveDto(Category category, int sortOrder, Category.SortMode sortMode) {
        org.friesoft.porturl.dto.Category dto = new org.friesoft.porturl.dto.Category();
        dto.setId(category.getId());
        dto.setName(category.getName());
        dto.setSortOrder(sortOrder);
        dto.setApplicationSortMode(org.friesoft.porturl.dto.Category.ApplicationSortModeEnum.fromValue(sortMode.name()));
        dto.setDescription(category.getDescription());
        dto.setIsPersonal(category.isPersonal());
        return dto;
    }

    /**
     * Reorders categories for the current user by writing user_category_preference.
     */
    @Transactional
    public void reorderCategoriesForCurrentUser(List<CategoryReorderRequest> requests) {
        User user = userService.getOrProvisionCurrentUser();
        List<EffectiveCategory> currentOrdered = resolveAccessibleCategories(Optional.of(user));
        Map<Long, EffectiveCategory> accessibleMap = currentOrdered.stream()
                .collect(Collectors.toMap(ec -> ec.category().getId(), ec -> ec));

        Map<Long, UserCategoryPreference> existingPrefs = preferenceRepository.findByUserIdOrderBySortOrderAsc(user.getId())
                .stream()
                .collect(Collectors.toMap(p -> p.getId().getCategoryId(), p -> p, (a, b) -> a));

        List<CategoryReorderRequest> sortedRequests = new ArrayList<>(requests != null ? requests : List.of());
        sortedRequests.sort(Comparator.comparing(
                CategoryReorderRequest::getSortOrder,
                Comparator.nullsLast(Comparator.naturalOrder())));

        LinkedHashSet<Long> finalOrderIds = new LinkedHashSet<>();
        for (CategoryReorderRequest req : sortedRequests) {
            if (req.getId() != null && accessibleMap.containsKey(req.getId())) {
                finalOrderIds.add(req.getId());
            }
        }
        for (EffectiveCategory ec : currentOrdered) {
            finalOrderIds.add(ec.category().getId());
        }

        List<UserCategoryPreference> toSave = new ArrayList<>(finalOrderIds.size());
        int index = 0;
        for (Long catId : finalOrderIds) {
            UserCategoryPreference pref = existingPrefs.get(catId);
            if (pref == null) {
                pref = new UserCategoryPreference(user, accessibleMap.get(catId).category(), index, null);
            } else {
                pref.setSortOrder(index);
            }
            toSave.add(pref);
            index++;
        }
        preferenceRepository.saveAll(toSave);
    }

    /**
     * Reorders applications inside a category for the current user.
     * Preserves any omitted apps (zero data loss) and auto-switches ALPHABETICAL -> CUSTOM for this user.
     */
    @Transactional
    public org.friesoft.porturl.dto.Category reorderApplicationsInCategoryForCurrentUser(Long categoryId, List<Long> applicationIds) {
        User user = userService.getOrProvisionCurrentUser();
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        if (!canUserAccessCategory(category, Optional.of(user))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this category");
        }

        materializeCategoryForUser(user, category);

        List<UserApplicationPlacement> existingPlacements =
                placementRepository.findByUserIdAndCategoryIdOrderBySortOrderAsc(user.getId(), categoryId);
        Map<Long, UserApplicationPlacement> byAppId = existingPlacements.stream()
                .collect(Collectors.toMap(p -> p.getId().getApplicationId(), p -> p, (a, b) -> a));

        List<UserApplicationPlacement> ordered = new ArrayList<>(existingPlacements.size());
        Set<Long> seen = new HashSet<>();

        if (applicationIds != null) {
            for (Long appId : applicationIds) {
                if (appId != null && seen.add(appId) && byAppId.containsKey(appId)) {
                    ordered.add(byAppId.get(appId));
                }
            }
        }
        for (UserApplicationPlacement p : existingPlacements) {
            if (seen.add(p.getId().getApplicationId())) {
                ordered.add(p);
            }
        }

        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).setSortOrder(i);
        }
        placementRepository.saveAll(ordered);

        // Auto-switch ALPHABETICAL -> CUSTOM for this user only
        Category.SortMode currentMode = getEffectiveSortMode(category, Optional.of(user));
        if (currentMode == Category.SortMode.ALPHABETICAL) {
            setUserCategorySortModeInternal(user, category, Category.SortMode.CUSTOM);
            currentMode = Category.SortMode.CUSTOM;
        }

        int sortOrder = getEffectiveCategorySortOrder(user, category);
        return mapToEffectiveDto(category, sortOrder, currentMode);
    }

    /**
     * Moves an application within a category or across categories for the current user.
     */
    @Transactional
    public org.friesoft.porturl.dto.Category moveApplicationForCurrentUser(Long appId, MoveApplicationRequest request) {
        User user = userService.getOrProvisionCurrentUser();
        Application app = applicationRepository.findById(appId)
                .orElseThrow(() -> new ApplicationNotFoundException(appId));
        if (!canCurrentUserAccessApplication(app)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this application");
        }

        Category fromCat = categoryRepository.findById(request.getFromCategoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Source category not found"));
        Category toCat = categoryRepository.findById(request.getToCategoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Target category not found"));

        if (!canUserAccessCategory(fromCat, Optional.of(user)) || !canUserAccessCategory(toCat, Optional.of(user))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access target or source category");
        }

        // Materialize involved categories & app so untouched categories/apps retain their placements
        materializeCategoryForUser(user, fromCat);
        if (!fromCat.getId().equals(toCat.getId())) {
            materializeCategoryForUser(user, toCat);
        }
        materializeAppIfNeeded(user, app);

        if (fromCat.getId().equals(toCat.getId())) {
            List<UserApplicationPlacement> placements = new ArrayList<>(
                    placementRepository.findByUserIdAndCategoryIdOrderBySortOrderAsc(user.getId(), fromCat.getId()));
            UserApplicationPlacement moving = null;
            Iterator<UserApplicationPlacement> it = placements.iterator();
            while (it.hasNext()) {
                UserApplicationPlacement p = it.next();
                if (p.getId().getApplicationId().equals(appId)) {
                    moving = p;
                    it.remove();
                    break;
                }
            }
            if (moving == null) {
                moving = new UserApplicationPlacement(user, fromCat, app, 0);
            }
            int targetIdx = clampIndex(request.getTargetIndex(), placements.size());
            placements.add(targetIdx, moving);
            for (int i = 0; i < placements.size(); i++) {
                placements.get(i).setSortOrder(i);
            }
            placementRepository.saveAll(placements);

            Category.SortMode mode = getEffectiveSortMode(fromCat, Optional.of(user));
            if (mode == Category.SortMode.ALPHABETICAL) {
                setUserCategorySortModeInternal(user, fromCat, Category.SortMode.CUSTOM);
                mode = Category.SortMode.CUSTOM;
            }
            return mapToEffectiveDto(toCat, getEffectiveCategorySortOrder(user, toCat), mode);
        }

        // Cross-category move: remove from source and compact source
        placementRepository.deleteByIdUserIdAndIdCategoryIdAndIdApplicationId(user.getId(), fromCat.getId(), appId);
        entityManager.flush();
        compactUserCategory(user.getId(), fromCat.getId());

        // Insert or reposition in target without duplication
        List<UserApplicationPlacement> targetPlacements = new ArrayList<>(
                placementRepository.findByUserIdAndCategoryIdOrderBySortOrderAsc(user.getId(), toCat.getId()));
        UserApplicationPlacement targetPlacement = null;
        Iterator<UserApplicationPlacement> it = targetPlacements.iterator();
        while (it.hasNext()) {
            UserApplicationPlacement p = it.next();
            if (p.getId().getApplicationId().equals(appId)) {
                targetPlacement = p;
                it.remove();
                break;
            }
        }
        if (targetPlacement == null) {
            targetPlacement = new UserApplicationPlacement(user, toCat, app, targetPlacements.size());
        }

        Category.SortMode toMode = getEffectiveSortMode(toCat, Optional.of(user));
        if (toMode == Category.SortMode.ALPHABETICAL) {
            targetPlacements.add(targetPlacement);
            NaturalOrderComparator naturalOrder = new NaturalOrderComparator();
            targetPlacements.sort((a, b) -> {
                String nameA = a.getApplication().getName() != null ? a.getApplication().getName() : "";
                String nameB = b.getApplication().getName() != null ? b.getApplication().getName() : "";
                int cmp = naturalOrder.compare(nameA, nameB);
                return cmp != 0 ? cmp : Long.compare(a.getId().getApplicationId(), b.getId().getApplicationId());
            });
        } else {
            int targetIdx = clampIndex(request.getTargetIndex(), targetPlacements.size());
            targetPlacements.add(targetIdx, targetPlacement);
        }

        for (int i = 0; i < targetPlacements.size(); i++) {
            targetPlacements.get(i).setSortOrder(i);
        }
        placementRepository.saveAll(targetPlacements);

        return mapToEffectiveDto(toCat, getEffectiveCategorySortOrder(user, toCat), toMode);
    }

    /**
     * Sets which categories an application appears in for the current user (supports multiple categories).
     */
    @Transactional
    public void setApplicationCategoriesForCurrentUser(Long appId, List<Long> categoryIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one category must be selected");
        }
        User user = userService.getOrProvisionCurrentUser();
        Application app = applicationRepository.findById(appId)
                .orElseThrow(() -> new ApplicationNotFoundException(appId));
        if (!canCurrentUserAccessApplication(app)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this application");
        }

        LinkedHashSet<Long> targetCatIds = new LinkedHashSet<>();
        Map<Long, Category> targetCategories = new LinkedHashMap<>();
        for (Long catId : categoryIds) {
            if (catId == null) continue;
            Category cat = categoryRepository.findById(catId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found: " + catId));
            if (!canUserAccessCategory(cat, Optional.of(user))) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access category: " + catId);
            }
            targetCatIds.add(catId);
            targetCategories.put(catId, cat);
        }
        if (targetCatIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one valid category must be selected");
        }

        // Materialize current placements of app so untouched categories are accounted for
        materializeAppIfNeeded(user, app);

        List<UserApplicationPlacement> existing = placementRepository.findByUserIdAndApplicationId(user.getId(), appId);
        Set<Long> existingCatIds = existing.stream()
                .map(p -> p.getId().getCategoryId())
                .collect(Collectors.toSet());

        // Remove deselected categories
        List<Long> removedCatIds = new ArrayList<>();
        for (UserApplicationPlacement p : existing) {
            if (!targetCatIds.contains(p.getId().getCategoryId())) {
                removedCatIds.add(p.getId().getCategoryId());
                placementRepository.delete(p);
            }
        }
        if (!removedCatIds.isEmpty()) {
            entityManager.flush();
            for (Long removedCatId : removedCatIds) {
                compactUserCategory(user.getId(), removedCatId);
            }
        }

        // Add newly selected categories
        for (Long targetCatId : targetCatIds) {
            if (!existingCatIds.contains(targetCatId)) {
                Category targetCat = targetCategories.get(targetCatId);
                Integer maxOrder = placementRepository.findMaxSortOrder(user.getId(), targetCatId);
                int nextOrder = maxOrder != null ? maxOrder + 1 : 0;
                placementRepository.save(new UserApplicationPlacement(user, targetCat, app, nextOrder));
            }
        }
    }

    /**
     * Updates the current user's preferred applicationSortMode for any accessible category (global or personal).
     */
    @Transactional
    public org.friesoft.porturl.dto.Category updateCategorySortModeForCurrentUser(Long categoryId, Category.SortMode newMode) {
        User user = userService.getOrProvisionCurrentUser();
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        if (!canUserAccessCategory(category, Optional.of(user))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this category");
        }

        Category.SortMode previousMode = getEffectiveSortMode(category, Optional.of(user));
        if (previousMode == Category.SortMode.ALPHABETICAL && newMode == Category.SortMode.CUSTOM) {
            // Freeze current alphabetical order as the starting custom order so items don't jump
            materializeCategoryForUser(user, category);
        }

        setUserCategorySortModeInternal(user, category, newMode);
        return mapToEffectiveDto(category, getEffectiveCategorySortOrder(user, category), newMode);
    }

    /**
     * Resets the current user's category order, sort mode overrides, and app placements to global defaults.
     * Personal categories remain intact.
     */
    @Transactional
    public void resetLayoutForCurrentUser() {
        User user = userService.getOrProvisionCurrentUser();
        placementRepository.deleteByIdUserId(user.getId());
        preferenceRepository.deleteByIdUserId(user.getId());
        entityManager.flush();
    }

    /**
     * Admin-only: pushes the current admin user's effective ordering of GLOBAL categories
     * and global-category app placements into the global defaults (category + application_category_link).
     */
    @Transactional
    public void saveCurrentAdminLayoutAsGlobalDefault() {
        if (!isCurrentUserAdmin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role required");
        }
        User admin = userService.getOrProvisionCurrentUser();
        List<EffectiveCategory> effectiveCategories = resolveAccessibleCategories(Optional.of(admin));
        List<EffectiveCategory> globalCategories = effectiveCategories.stream()
                .filter(ec -> !ec.category().isPersonal())
                .toList();

        Map<Long, Category.SortMode> modeMap = globalCategories.stream()
                .collect(Collectors.toMap(ec -> ec.category().getId(), EffectiveCategory::sortMode));
        List<Application> allApps = applicationRepository.findAll();
        Map<Long, List<Application>> appsByCategory = resolveEffectiveApplicationsByCategory(
                Optional.of(admin), allApps, modeMap);

        // 1. Update global category sort orders and sort modes
        List<Category> catsToSave = new ArrayList<>(globalCategories.size());
        for (int i = 0; i < globalCategories.size(); i++) {
            EffectiveCategory ec = globalCategories.get(i);
            Category cat = ec.category();
            cat.setSortOrder(i);
            cat.setApplicationSortMode(ec.sortMode());
            catsToSave.add(cat);
        }
        categoryRepository.saveAll(catsToSave);

        // 2. Sync application_category_link for every global category
        for (EffectiveCategory ec : globalCategories) {
            Category cat = ec.category();
            List<Application> orderedApps = appsByCategory.getOrDefault(cat.getId(), List.of());
            linkRepository.deleteByIdCategoryId(cat.getId());
            entityManager.flush();

            List<ApplicationCategoryLink> newLinks = new ArrayList<>(orderedApps.size());
            for (int i = 0; i < orderedApps.size(); i++) {
                newLinks.add(new ApplicationCategoryLink(cat, orderedApps.get(i), i));
            }
            linkRepository.saveAll(newLinks);
        }
        entityManager.flush();
    }

    /**
     * Ensures all visible apps currently in {@code category} for {@code user} have explicit rows
     * in user_application_placement, preserving their current visual order and other category memberships.
     */
    private void materializeCategoryForUser(User user, Category category) {
        List<Application> visibleApps = getVisibleApplicationEntities();
        Category.SortMode effectiveMode = getEffectiveSortMode(category, Optional.of(user));
        Map<Long, List<Application>> resolved = resolveEffectiveApplicationsByCategory(
                Optional.of(user), visibleApps, Map.of(category.getId(), effectiveMode));
        List<Application> appsInCategory = resolved.getOrDefault(category.getId(), List.of());

        // First, materialize any untouched apps across ALL their default categories so none are lost
        for (Application app : appsInCategory) {
            materializeAppIfNeeded(user, app);
        }

        // Now ensure placements in this category match the current visual order
        List<UserApplicationPlacement> currentPlacements =
                placementRepository.findByUserIdAndCategoryIdOrderBySortOrderAsc(user.getId(), category.getId());
        Map<Long, UserApplicationPlacement> byAppId = currentPlacements.stream()
                .collect(Collectors.toMap(p -> p.getId().getApplicationId(), p -> p, (a, b) -> a));

        List<UserApplicationPlacement> toSave = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int index = 0;
        for (Application app : appsInCategory) {
            UserApplicationPlacement p = byAppId.get(app.getId());
            if (p == null) {
                p = new UserApplicationPlacement(user, category, app, index);
            } else {
                p.setSortOrder(index);
            }
            toSave.add(p);
            seen.add(app.getId());
            index++;
        }
        // Preserve any non-visible placements at the end
        for (UserApplicationPlacement p : currentPlacements) {
            if (!seen.contains(p.getId().getApplicationId())) {
                p.setSortOrder(index++);
                toSave.add(p);
            }
        }
        placementRepository.saveAll(toSave);
        entityManager.flush();
    }

    /**
     * If {@code user} has no placement rows for {@code app} yet, copies {@code app}'s global
     * default tags into user_application_placement.
     */
    private void materializeAppIfNeeded(User user, Application app) {
        if (placementRepository.existsByIdUserIdAndIdApplicationId(user.getId(), app.getId())) {
            return;
        }
        List<ApplicationCategoryLink> defaultLinks = linkRepository.findByApplicationId(app.getId());
        for (ApplicationCategoryLink link : defaultLinks) {
            Integer maxOrder = placementRepository.findMaxSortOrder(user.getId(), link.getId().getCategoryId());
            int order = maxOrder != null ? Math.max(maxOrder + 1, link.getSortOrder()) : link.getSortOrder();
            placementRepository.save(new UserApplicationPlacement(user, link.getCategory(), app, order));
        }
        entityManager.flush();
    }

    private void compactUserCategory(Long userId, Long categoryId) {
        List<UserApplicationPlacement> remaining =
                placementRepository.findByUserIdAndCategoryIdOrderBySortOrderAsc(userId, categoryId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setSortOrder(i);
        }
        placementRepository.saveAll(remaining);
    }

    private void setUserCategorySortModeInternal(User user, Category category, Category.SortMode mode) {
        if (category.isPersonal() && category.getOwner().getId().equals(user.getId())) {
            category.setApplicationSortMode(mode);
            categoryRepository.save(category);
        }
        UserCategoryPreference pref = preferenceRepository
                .findByIdUserIdAndIdCategoryId(user.getId(), category.getId())
                .orElseGet(() -> {
                    int order = getEffectiveCategorySortOrder(user, category);
                    return new UserCategoryPreference(user, category, order, mode);
                });
        pref.setApplicationSortMode(mode);
        preferenceRepository.save(pref);
    }

    private int getEffectiveCategorySortOrder(User user, Category category) {
        List<EffectiveCategory> ordered = resolveAccessibleCategories(Optional.of(user));
        for (EffectiveCategory ec : ordered) {
            if (ec.category().getId().equals(category.getId())) {
                return ec.sortOrder();
            }
        }
        return category.getSortOrder() != null ? category.getSortOrder() : 0;
    }

    private int clampIndex(Integer targetIndex, int size) {
        if (targetIndex == null || targetIndex < 0) {
            return size;
        }
        return Math.min(targetIndex, size);
    }
}
