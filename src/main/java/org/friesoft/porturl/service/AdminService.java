package org.friesoft.porturl.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import lombok.extern.slf4j.Slf4j;
import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.dto.ApplicationExport;
import org.friesoft.porturl.dto.BrandingExport;
import org.friesoft.porturl.dto.CategoryExport;
import org.friesoft.porturl.dto.ExportData;
import org.friesoft.porturl.entities.Application;
import org.friesoft.porturl.entities.ApplicationCategoryLink;
import org.friesoft.porturl.entities.BrandingSettings;
import org.friesoft.porturl.entities.Category;
import org.friesoft.porturl.entities.User;
import org.friesoft.porturl.repositories.ApplicationCategoryLinkRepository;
import org.friesoft.porturl.repositories.ApplicationRepository;
import org.friesoft.porturl.repositories.BrandingSettingsRepository;
import org.friesoft.porturl.repositories.CategoryRepository;
import org.friesoft.porturl.repositories.UserRepository;
import org.keycloak.representations.idm.RealmRepresentation;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class AdminService {
    private final ApplicationRepository applicationRepository;
    private final CategoryRepository categoryRepository;
    private final ApplicationCategoryLinkRepository linkRepository;
    private final UserRepository userRepository;
    private final BrandingSettingsRepository brandingSettingsRepository;
    private final ApplicationService applicationService;
    private final UserService userService;
    private final FileStorageService fileStorageService;
    private final PorturlProperties properties;
    private final ObjectMapper yamlMapper;
    private String lastSyncedHash = "";
    private boolean isSyncing = false;

    public AdminService(ApplicationRepository applicationRepository,
                        CategoryRepository categoryRepository,
                        ApplicationCategoryLinkRepository linkRepository,
                        UserRepository userRepository,
                        BrandingSettingsRepository brandingSettingsRepository,
                        ApplicationService applicationService,
                        UserService userService,
                        FileStorageService fileStorageService,
                        PorturlProperties properties) {
        this.applicationRepository = applicationRepository;
        this.categoryRepository = categoryRepository;
        this.linkRepository = linkRepository;
        this.userRepository = userRepository;
        this.brandingSettingsRepository = brandingSettingsRepository;
        this.applicationService = applicationService;
        this.userService = userService;
        this.fileStorageService = fileStorageService;
        this.properties = properties;
        this.yamlMapper = new ObjectMapper(new YAMLFactory());
    }

    public boolean isSyncing() {
        return isSyncing;
    }

    public synchronized void exportToFile() {
        if (properties.getStorage().getType() != PorturlProperties.StorageType.YAML) {
            return;
        }
        try {
            ExportData data = exportData();
            String yaml = yamlMapper.writeValueAsString(data);

            String currentHash = Integer.toHexString(yaml.hashCode());
            if (currentHash.equals(lastSyncedHash)) {
                return;
            }

            Path path = Paths.get(properties.getStorage().getYamlPath());
            Files.writeString(path, yaml);
            this.lastSyncedHash = currentHash;
            log.debug("Database state exported to YAML.");
        } catch (IOException e) {
            log.error("Failed to export data to YAML file", e);
        }
    }

    @Transactional(readOnly = true)
    public ExportData exportData() {
        ExportData exportData = new ExportData();
        brandingSettingsRepository.findById(BrandingSettings.SINGLETON_ID)
                .map(this::mapBrandingToExport)
                .ifPresent(exportData::setBranding);
        // Only export global categories (personal user categories stay in SQL)
        List<Category> globalCategories = categoryRepository.findByOwnerIsNullOrderBySortOrderAscIdAsc();
        exportData.setCategories(globalCategories.stream()
                .map(this::mapCategoryToExport)
                .collect(Collectors.toList()));
        exportData.setApplications(applicationRepository.findAll().stream()
                .map(this::mapApplicationToExport)
                .collect(Collectors.toList()));
        exportData.setUsers(userRepository.findAll().stream()
                .map(userService::mapToDto)
                .collect(Collectors.toList()));
        return exportData;
    }

    public List<org.friesoft.porturl.dto.KeycloakClientDto> scanRealmForClients(String targetRealm) {
        String realmToUse = (targetRealm != null && !targetRealm.isBlank()) ? targetRealm : properties.getKeycloak().getRealm();
        if (realmToUse == null || realmToUse.isBlank()) {
            realmToUse = properties.getKeycloak().getAdmin().getRealm();
        }

        Set<String> internalClientIds = new HashSet<>(Arrays.asList(
            "account", "account-console", "admin-cli", "broker", "realm-management", "security-admin-console"
        ));

        if (properties.getKeycloak().getAdmin().getClientId() != null) {
            internalClientIds.add(properties.getKeycloak().getAdmin().getClientId());
        }
        if (properties.getKeycloak().getCrossRealm().getClientId() != null) {
            internalClientIds.add(properties.getKeycloak().getCrossRealm().getClientId());
        }

        try {
            return applicationService.getKeycloakAdminClient(realmToUse).realm(realmToUse).clients().findAll().stream()
                    .filter(client -> !internalClientIds.contains(client.getClientId()))
                    .map(client -> {
                        org.friesoft.porturl.dto.KeycloakClientDto dto = new org.friesoft.porturl.dto.KeycloakClientDto();
                        dto.setId(client.getId());
                        dto.setClientId(client.getClientId());
                        dto.setName(client.getName());
                        return dto;
                    })
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Failed to scan clients in realm {}", realmToUse, e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not scan realm: " + e.getMessage());
        }
    }

    public List<String> listRealms() {
        try {
            return applicationService.getKeycloakAdminClient("master").realms().findAll().stream()
                    .map(RealmRepresentation::getRealm)
                    .filter(name -> !name.equalsIgnoreCase("master"))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Failed to list realms", e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not list realms: " + e.getMessage());
        }
    }

    private CategoryExport mapCategoryToExport(Category category) {
        CategoryExport export = new CategoryExport();
        export.setId(category.getId());
        export.setName(category.getName());
        export.setSortOrder(category.getSortOrder());
        export.setDescription(category.getDescription());
        export.setApplicationSortMode(CategoryExport.ApplicationSortModeEnum.valueOf(category.getApplicationSortMode().name()));
        if (category.getId() != null) {
            List<String> orderedAppNames = linkRepository.findByCategoryIdOrderBySortOrderAsc(category.getId()).stream()
                    .map(link -> link.getApplication().getName())
                    .collect(Collectors.toList());
            export.setApplications(orderedAppNames);
        } else {
            export.setApplications(List.of());
        }
        return export;
    }

    private ApplicationExport mapApplicationToExport(Application app) {
        ApplicationExport export = new ApplicationExport();
        export.setId(app.getId());
        export.setName(app.getName());
        export.setUrl(app.getUrl());
        List<String> globalCategoryNames = app.getId() != null
                ? linkRepository.findByApplicationId(app.getId()).stream()
                        .map(ApplicationCategoryLink::getCategory)
                        .filter(c -> !c.isPersonal())
                        .map(Category::getName)
                        .collect(Collectors.toList())
                : List.of();
        export.setCategories(globalCategoryNames);
        export.setClientId(app.getClientId());
        export.setRealm(app.getRealm());

        List<String> roles;
        if (app.getClientId() != null && !app.getClientId().isBlank()) {
             roles = applicationService.getRolesForApplication(app.getId());
        } else {
            roles = new ArrayList<>();
        }
        export.setRoles(roles);

        if (app.getIcon() != null && !app.getIcon().isBlank()) {
            try {
                Path path = fileStorageService.load(app.getIcon());
                if (Files.exists(path)) {
                    byte[] bytes = Files.readAllBytes(path);
                    export.setIcon(Base64.getEncoder().encodeToString(bytes));
                }
            } catch (IOException e) {
                // Log error or ignore
            }
        }

        return export;
    }

    @Transactional
    public void importData(ExportData data, Jwt principal) {
        User creator = userRepository.findByProviderUserId(principal.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        syncData(data, creator);
    }

    @Transactional
    public synchronized void syncData(ExportData data, User creator) {
        log.info("Starting differential sync...");
        this.isSyncing = true;
        try {
            // --- 1. Load and Group Existing Global Data ---
            // Only sync global categories; personal categories & user layouts stay untouched in SQL.
            Map<String, List<Category>> existingCategoriesGrouped = categoryRepository.findByOwnerIsNullOrderBySortOrderAscIdAsc().stream()
                    .collect(Collectors.groupingBy(Category::getName));
            Map<String, List<Application>> existingAppsGrouped = applicationRepository.findAll().stream()
                    .collect(Collectors.groupingBy(Application::getName));

            Map<String, Category> synchronizedCategories = new HashMap<>();
            Map<String, Application> synchronizedApps = new HashMap<>();

            // --- 2. Sync Global Categories (Metadata only) ---
            log.debug("Syncing global categories...");
            Set<String> categoriesInYaml = new HashSet<>();
            int defaultCatOrder = 0;
            if (data.getCategories() != null) {
                for (CategoryExport catExport : data.getCategories()) {
                    String name = catExport.getName();
                    categoriesInYaml.add(name);
                    List<Category> existing = existingCategoriesGrouped.getOrDefault(name, List.of());

                    Category category;
                    if (existing.isEmpty()) {
                        category = new Category();
                    } else {
                        category = existing.get(0);
                        for (int i = 1; i < existing.size(); i++) {
                            linkRepository.deleteByIdCategoryId(existing.get(i).getId());
                            categoryRepository.delete(existing.get(i));
                        }
                    }

                    category.setName(name);
                    category.setOwner(null);
                    category.setSortOrder(catExport.getSortOrder() != null ? catExport.getSortOrder() : defaultCatOrder);
                    category.setDescription(catExport.getDescription());
                    if (catExport.getApplicationSortMode() != null) {
                        category.setApplicationSortMode(Category.SortMode.valueOf(catExport.getApplicationSortMode().name()));
                    }

                    synchronizedCategories.put(name, categoryRepository.save(category));
                    defaultCatOrder++;
                }
            }

            // Remove global categories not in YAML
            existingCategoriesGrouped.forEach((name, list) -> {
                if (!categoriesInYaml.contains(name)) {
                    for (Category c : list) {
                        if (c.getId() != null) {
                            linkRepository.deleteByIdCategoryId(c.getId());
                        }
                    }
                    categoryRepository.deleteAll(list);
                }
            });

            // --- 3. Sync Applications (Metadata only) ---
            log.debug("Syncing applications...");
            Set<String> appsInYaml = new HashSet<>();
            if (data.getApplications() != null) {
                for (ApplicationExport appExport : data.getApplications()) {
                    String name = appExport.getName();
                    appsInYaml.add(name);
                    List<Application> existing = existingAppsGrouped.getOrDefault(name, List.of());

                    Application app;
                    if (existing.isEmpty()) {
                        app = new Application();
                    } else {
                        app = existing.get(0);
                        for (int i = 1; i < existing.size(); i++) {
                            if (existing.get(i).getId() != null) {
                                linkRepository.deleteByIdApplicationId(existing.get(i).getId());
                            }
                            applicationRepository.delete(existing.get(i));
                        }
                    }

                    app.setName(name);
                    app.setUrl(appExport.getUrl());
                    app.setClientId(appExport.getClientId());
                    app.setRealm(appExport.getRealm());

                    if (app.getCreatedBy() == null && creator != null) {
                        app.setCreatedBy(creator);
                    }
                    if (appExport.getIcon() != null) {
                        updateIconIfChanged(app, appExport.getIcon());
                    }

                    Application savedApp = applicationRepository.save(app);
                    synchronizedApps.put(name, savedApp);

                    applicationService.createAccessRole(savedApp);
                    if (savedApp.getClientId() != null && !savedApp.getClientId().isBlank()) {
                        applicationService.createClientRoles(savedApp, appExport.getRoles());
                    }
                }
            }

            // Remove applications not in YAML
            existingAppsGrouped.forEach((name, list) -> {
                if (!appsInYaml.contains(name)) {
                    for (Application a : list) {
                        if (a.getId() != null) {
                            linkRepository.deleteByIdApplicationId(a.getId());
                        }
                    }
                    applicationRepository.deleteAll(list);
                }
            });

            categoryRepository.flush();
            applicationRepository.flush();

            // --- 4. Rebuild Global Default Links preserving custom CategoryExport.applications order ---
            log.debug("Rebuilding global application-category default links...");
            for (Category category : synchronizedCategories.values()) {
                if (category.getId() != null) {
                    linkRepository.deleteByIdCategoryId(category.getId());
                }
            }
            linkRepository.flush();

            Map<String, LinkedHashSet<String>> orderedAppsByCatName = new HashMap<>();
            // 4a. Honor explicit ordered application list on CategoryExport first
            if (data.getCategories() != null) {
                for (CategoryExport catExport : data.getCategories()) {
                    LinkedHashSet<String> set = orderedAppsByCatName.computeIfAbsent(catExport.getName(), k -> new LinkedHashSet<>());
                    if (catExport.getApplications() != null) {
                        for (String appName : catExport.getApplications()) {
                            if (synchronizedApps.containsKey(appName)) {
                                set.add(appName);
                            }
                        }
                    }
                }
            }
            // 4b. Append any tags declared on ApplicationExport.categories (backward compatible)
            if (data.getApplications() != null) {
                for (ApplicationExport appExport : data.getApplications()) {
                    if (appExport.getCategories() != null && synchronizedApps.containsKey(appExport.getName())) {
                        for (String catName : appExport.getCategories()) {
                            if (synchronizedCategories.containsKey(catName)) {
                                orderedAppsByCatName.computeIfAbsent(catName, k -> new LinkedHashSet<>())
                                        .add(appExport.getName());
                            }
                        }
                    }
                }
            }

            List<ApplicationCategoryLink> linksToSave = new ArrayList<>();
            for (Map.Entry<String, LinkedHashSet<String>> entry : orderedAppsByCatName.entrySet()) {
                Category category = synchronizedCategories.get(entry.getKey());
                if (category == null) continue;
                int order = 0;
                for (String appName : entry.getValue()) {
                    Application app = synchronizedApps.get(appName);
                    if (app != null) {
                        linksToSave.add(new ApplicationCategoryLink(category, app, order++));
                    }
                }
            }
            linkRepository.saveAll(linksToSave);
            linkRepository.flush();

            // Enforce alphabetical order on ALPHABETICAL global categories
            synchronizedCategories.values().forEach(applicationService::enforceGlobalApplicationSortOrder);

            log.info("Differential sync logic completed.");

            // --- 5. Sync Users ---
            log.debug("Syncing users...");
            Set<String> usersInYaml = new HashSet<>();
            if (data.getUsers() != null) {
                for (org.friesoft.porturl.dto.User userDto : data.getUsers()) {
                    usersInYaml.add(userDto.getUsername());

                    Optional<User> existingUser = Optional.empty();
                    if (userDto.getProviderUserId() != null) {
                        existingUser = userRepository.findByProviderUserId(userDto.getProviderUserId());
                    }
                    if (existingUser.isEmpty()) {
                        existingUser = userRepository.findByUsername(userDto.getUsername());
                    }

                    existingUser.ifPresentOrElse(
                        user -> userService.update(user.getId(), withResolvedProviderUserId(userDto, user)),
                        () -> userService.save(userDto, false)
                    );
                }
            }

            userRepository.findAll().forEach(user -> {
                if (!usersInYaml.contains(user.getUsername()) && (creator == null || !user.getUsername().equals(creator.getUsername()))) {
                    try {
                        boolean isAdmin = isAdminUserOrMissingInKeycloak(user.getId());
                        if (!isAdmin) {
                            userService.delete(user.getId());
                        } else {
                            log.warn("Skipping automatic removal of admin user: {}", user.getUsername());
                        }
                    } catch (Exception e) {
                        log.error("Failed to remove user '{}' during sync; keeping local record for retry: {}",
                                user.getUsername(), e.getMessage());
                    }
                }
            });

            if (data.getBranding() != null) {
                syncBranding(data.getBranding());
            }

            try {
                this.lastSyncedHash = Integer.toHexString(yamlMapper.writeValueAsString(data).hashCode());
            } catch (Exception e) {
                log.warn("Failed to calculate sync hash", e);
            }
        } finally {
            this.isSyncing = false;
        }
    }

    private boolean isAdminUserOrMissingInKeycloak(Long userId) {
        try {
            return userService.getUserRoles(userId).stream()
                    .anyMatch(r -> r.equalsIgnoreCase("admin") || r.equalsIgnoreCase("role_admin")
                            || r.startsWith("ROLE_ADMIN"));
        } catch (jakarta.ws.rs.WebApplicationException e) {
            if (e.getResponse() != null && e.getResponse().getStatus() == 404) {
                return false;
            }
            throw e;
        }
    }

    private org.friesoft.porturl.dto.User withResolvedProviderUserId(
            org.friesoft.porturl.dto.User source, User existing) {
        String resolved = UserService.normalizeBlank(existing.getProviderUserId());
        String incoming = UserService.normalizeBlank(source.getProviderUserId());
        if (java.util.Objects.equals(resolved, incoming)) {
            return source;
        }
        org.friesoft.porturl.dto.User copy = new org.friesoft.porturl.dto.User();
        copy.setId(source.getId());
        copy.setUsername(source.getUsername());
        copy.setEmail(source.getEmail());
        copy.setFirstName(source.getFirstName());
        copy.setLastName(source.getLastName());
        copy.setProviderUserId(resolved);
        copy.setImage(source.getImage());
        return copy;
    }

    private BrandingExport mapBrandingToExport(BrandingSettings settings) {
        BrandingExport export = new BrandingExport();
        export.setName(settings.getAppName());
        String logo = settings.getLogo();
        if (logo == null || logo.isBlank()) {
            export.setLogo("");
        } else if (!BrandingService.isLocalFilename(logo)) {
            export.setLogo(logo);
        } else {
            try {
                Path path = fileStorageService.load(logo);
                if (Files.exists(path)) {
                    byte[] bytes = Files.readAllBytes(path);
                    export.setLogo(Base64.getEncoder().encodeToString(bytes));
                }
            } catch (IOException e) {
                log.warn("Failed to read branding logo {} for export", logo, e);
            }
        }
        export.setColorSource(settings.getColorSource());
        export.setPredefinedPalette(settings.getPredefinedPalette());
        export.setCustomColor(settings.getCustomColor());
        export.setAllowUserColorOverride(settings.getAllowUserColorOverride());
        return export;
    }

    private void syncBranding(BrandingExport brandingExport) {
        BrandingSettings settings = brandingSettingsRepository.findById(BrandingSettings.SINGLETON_ID)
                .orElseGet(() -> new BrandingSettings(BrandingSettings.SINGLETON_ID, null, null, null, null, null, null));

        String name = brandingExport.getName();
        settings.setAppName(name != null && !name.isBlank() ? name.trim() : null);

        String logo = brandingExport.getLogo();
        if (logo == null || logo.isBlank()) {
            settings.setLogo("");
        } else if (!BrandingService.isLocalFilename(logo)) {
            settings.setLogo(logo.trim());
        } else {
            String storedFilename = saveBase64Image(logo);
            if (storedFilename != null) {
                settings.setLogo(storedFilename);
            }
        }

        String normalizedColorSource = BrandingService.normalizeColorSource(brandingExport.getColorSource());
        settings.setColorSource(normalizedColorSource != null ? normalizedColorSource : "");
        if ("predefined".equals(normalizedColorSource)) {
            settings.setPredefinedPalette(BrandingService.normalizePalette(brandingExport.getPredefinedPalette()));
            settings.setCustomColor(null);
        } else if ("custom".equals(normalizedColorSource)) {
            settings.setPredefinedPalette(null);
            settings.setCustomColor(BrandingService.normalizeHexColor(brandingExport.getCustomColor()));
        } else {
            settings.setPredefinedPalette(null);
            settings.setCustomColor(null);
        }
        settings.setAllowUserColorOverride(
                brandingExport.getAllowUserColorOverride() != null
                        ? brandingExport.getAllowUserColorOverride()
                        : Boolean.TRUE
        );
        brandingSettingsRepository.save(settings);
    }

    private void updateIconIfChanged(Application app, String iconBase64) {
        app.setIcon(syncBase64Image(app.getIcon(), iconBase64));
    }

    private String syncBase64Image(String existingFilename, String base64) {
        if (base64 == null || base64.isBlank()) return null;
        return saveBase64Image(base64);
    }

    public void updateSyncHash(ExportData data) {
        try {
            this.lastSyncedHash = Integer.toHexString(yamlMapper.writeValueAsString(data).hashCode());
        } catch (Exception e) {
            log.warn("Failed to calculate sync hash", e);
        }
    }

    private String saveBase64Image(String base64) {
        if (base64 == null || base64.isBlank()) return null;
        try {
            byte[] bytes = Base64.getDecoder().decode(base64);
            String extension = detectImageExtension(bytes);
            String filename = UUID.randomUUID().toString() + "." + extension;
            return fileStorageService.storeBytes(bytes, filename);
        } catch (Exception e) {
            return null;
        }
    }

    private String detectImageExtension(byte[] bytes) {
        if (bytes.length >= 4 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return "png";
        }
        if (bytes.length >= 3 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF) {
            return "jpg";
        }
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        if (bytes.length >= 4 && bytes[0] == 0x00 && bytes[1] == 0x00 && bytes[2] == 0x01 && bytes[3] == 0x00) {
            return "ico";
        }
        String prefix = new String(bytes, 0, Math.min(bytes.length, 256), StandardCharsets.UTF_8).trim().toLowerCase(Locale.ROOT);
        if (prefix.startsWith("<svg") || (prefix.startsWith("<?xml") && prefix.contains("<svg"))) {
            return "svg";
        }
        return "png";
    }
}
