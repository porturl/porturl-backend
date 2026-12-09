package org.friesoft.porturl.service;

import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.dto.Branding;
import org.friesoft.porturl.dto.BrandingUpdateRequest;
import org.friesoft.porturl.entities.BrandingSettings;
import org.friesoft.porturl.repositories.BrandingSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class BrandingService {

    public static final String DEFAULT_APP_NAME = "porturl";
    public static final String DEFAULT_PALETTE = "Default";
    public static final String DEFAULT_CUSTOM_COLOR = "#4F46E5";

    private static final List<String> VALID_PALETTES = List.of(
            "Default", "Ocean", "Forest", "Sunset", "Rose", "Monochrome"
    );
    private static final Pattern HEX_COLOR_PATTERN = Pattern.compile("^#?([0-9a-fA-F]{6}|[0-9a-fA-F]{3})$");

    private final BrandingSettingsRepository brandingSettingsRepository;
    private final PorturlProperties properties;

    public BrandingService(BrandingSettingsRepository brandingSettingsRepository,
                           PorturlProperties properties) {
        this.brandingSettingsRepository = brandingSettingsRepository;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public Branding getBranding() {
        Optional<BrandingSettings> storedOpt = brandingSettingsRepository.findById(BrandingSettings.SINGLETON_ID);
        return buildBrandingDto(storedOpt.orElse(null));
    }

    @Transactional(readOnly = true)
    public Optional<BrandingSettings> getStoredSettings() {
        return brandingSettingsRepository.findById(BrandingSettings.SINGLETON_ID);
    }

    @Transactional
    public Branding updateBranding(BrandingUpdateRequest request) {
        BrandingSettings settings = brandingSettingsRepository.findById(BrandingSettings.SINGLETON_ID)
                .orElseGet(() -> new BrandingSettings(BrandingSettings.SINGLETON_ID, null, null, null, null, null, null));

        String rawName = request != null ? request.getName() : null;
        String trimmedName = (rawName != null && !rawName.isBlank()) ? rawName.trim() : null;
        settings.setAppName(trimmedName);

        String rawLogo = request != null ? request.getLogo() : null;
        // Empty string explicitly clears logo to the default porturl icon even if an env var is set;
        // non-blank string overrides with the given filename or URL.
        String normalizedLogo = (rawLogo != null && !rawLogo.isBlank()) ? rawLogo.trim() : "";
        settings.setLogo(normalizedLogo);

        String normalizedColorSource = normalizeColorSource(request != null ? request.getColorSource() : null);
        // Empty string explicitly clears brand color scheme back to app default even if env var is set.
        settings.setColorSource(normalizedColorSource != null ? normalizedColorSource : "");
        if ("predefined".equals(normalizedColorSource)) {
            settings.setPredefinedPalette(normalizePalette(request.getPredefinedPalette()));
            settings.setCustomColor(null);
        } else if ("custom".equals(normalizedColorSource)) {
            settings.setPredefinedPalette(null);
            settings.setCustomColor(normalizeHexColor(request.getCustomColor()));
        } else {
            settings.setPredefinedPalette(null);
            settings.setCustomColor(null);
        }

        Boolean allowOverride = request != null ? request.getAllowUserColorOverride() : null;
        settings.setAllowUserColorOverride(allowOverride != null ? allowOverride : Boolean.TRUE);

        BrandingSettings saved = brandingSettingsRepository.save(settings);
        return buildBrandingDto(saved);
    }

    @Transactional
    public Branding resetBranding() {
        brandingSettingsRepository.deleteById(BrandingSettings.SINGLETON_ID);
        return buildBrandingDto(null);
    }

    /**
     * Returns the stored logo filename if a local file in FileStorageService is referenced
     * (used by ImageCleanupService to avoid pruning active branding logos).
     */
    @Transactional(readOnly = true)
    public Optional<String> getActiveStoredLogoFilename() {
        Optional<BrandingSettings> stored = brandingSettingsRepository.findById(BrandingSettings.SINGLETON_ID);
        if (stored.isPresent()) {
            String logo = stored.get().getLogo();
            if (isLocalFilename(logo)) {
                return Optional.of(logo.trim());
            }
            return Optional.empty();
        }
        String envLogo = getEnvLogo();
        if (isLocalFilename(envLogo)) {
            return Optional.of(envLogo);
        }
        return Optional.empty();
    }

    public String getEnvLogo() {
        PorturlProperties.Branding brandingProps = properties.getBranding();
        if (brandingProps == null || brandingProps.getLogo() == null || brandingProps.getLogo().isBlank()) {
            return null;
        }
        return brandingProps.getLogo().trim();
    }

    public String getEnvName() {
        PorturlProperties.Branding brandingProps = properties.getBranding();
        if (brandingProps == null || brandingProps.getName() == null || brandingProps.getName().isBlank()) {
            return null;
        }
        return brandingProps.getName().trim();
    }

    public static boolean isLocalFilename(String logo) {
        if (logo == null || logo.isBlank()) {
            return false;
        }
        String trimmed = logo.trim();
        return !trimmed.startsWith("http://")
                && !trimmed.startsWith("https://")
                && !trimmed.startsWith("/")
                && !trimmed.startsWith("data:");
    }

    public static String normalizeColorSource(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if ("predefined".equals(lower) || "custom".equals(lower)) {
            return lower;
        }
        return null;
    }

    public static String normalizePalette(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_PALETTE;
        }
        String trimmed = raw.trim();
        for (String candidate : VALID_PALETTES) {
            if (candidate.equalsIgnoreCase(trimmed)) {
                return candidate;
            }
        }
        return DEFAULT_PALETTE;
    }

    public static String normalizeHexColor(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_CUSTOM_COLOR;
        }
        String trimmed = raw.trim();
        var matcher = HEX_COLOR_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return DEFAULT_CUSTOM_COLOR;
        }
        String hex = matcher.group(1);
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0)
                    + hex.charAt(1) + hex.charAt(1)
                    + hex.charAt(2) + hex.charAt(2);
        }
        return "#" + hex.toUpperCase(Locale.ROOT);
    }

    public String resolveLogoUrl(String logo) {
        if (logo == null || logo.isBlank()) {
            return null;
        }
        String trimmed = logo.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("/")) {
            return trimmed;
        }
        try {
            return ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/api/images/")
                    .path(trimmed)
                    .toUriString();
        } catch (IllegalStateException ignored) {
            return "/api/images/" + trimmed;
        }
    }

    private Branding buildBrandingDto(BrandingSettings stored) {
        PorturlProperties.Branding brandingProps = properties.getBranding();
        String envName = getEnvName();
        String envLogo = getEnvLogo();
        String defaultName = envName != null ? envName : DEFAULT_APP_NAME;

        String effectiveName = defaultName;
        String effectiveLogo = envLogo;
        String effectiveColorSource = normalizeColorSource(brandingProps != null ? brandingProps.getColorSource() : null);
        String effectivePalette = "predefined".equals(effectiveColorSource)
                ? normalizePalette(brandingProps.getPredefinedPalette())
                : null;
        String effectiveCustomColor = "custom".equals(effectiveColorSource)
                ? normalizeHexColor(brandingProps.getCustomColor())
                : null;
        boolean effectiveAllowOverride = brandingProps == null || brandingProps.isAllowUserColorOverride();
        boolean customized = stored != null;

        if (stored != null) {
            if (stored.getAppName() != null && !stored.getAppName().isBlank()) {
                effectiveName = stored.getAppName().trim();
            }
            if (stored.getLogo() != null) {
                effectiveLogo = stored.getLogo().isBlank() ? null : stored.getLogo().trim();
            }
            if (stored.getColorSource() != null) {
                effectiveColorSource = normalizeColorSource(stored.getColorSource());
                if ("predefined".equals(effectiveColorSource)) {
                    effectivePalette = normalizePalette(stored.getPredefinedPalette());
                    effectiveCustomColor = null;
                } else if ("custom".equals(effectiveColorSource)) {
                    effectivePalette = null;
                    effectiveCustomColor = normalizeHexColor(stored.getCustomColor());
                } else {
                    effectivePalette = null;
                    effectiveCustomColor = null;
                }
            }
            if (stored.getAllowUserColorOverride() != null) {
                effectiveAllowOverride = stored.getAllowUserColorOverride();
            }
        }

        Branding dto = new Branding();
        dto.setName(effectiveName);
        dto.setLogo(effectiveLogo);
        dto.setLogoUrl(resolveLogoUrl(effectiveLogo));
        dto.setCustomized(customized);
        dto.setDefaultName(defaultName);
        dto.setDefaultLogoUrl(resolveLogoUrl(envLogo));
        if (effectiveColorSource != null) {
            dto.setColorSource(Branding.ColorSourceEnum.fromValue(effectiveColorSource));
        }
        dto.setPredefinedPalette(effectivePalette);
        dto.setCustomColor(effectiveCustomColor);
        dto.setAllowUserColorOverride(effectiveAllowOverride);
        return dto;
    }
}
