package org.friesoft.porturl.service;

import org.friesoft.porturl.config.PorturlProperties;
import org.friesoft.porturl.dto.Branding;
import org.friesoft.porturl.dto.BrandingUpdateRequest;
import org.friesoft.porturl.entities.BrandingSettings;
import org.friesoft.porturl.repositories.BrandingSettingsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrandingServiceTest {

    @Mock
    private BrandingSettingsRepository repository;

    private PorturlProperties properties;
    private BrandingService brandingService;

    @BeforeEach
    void setUp() {
        properties = new PorturlProperties();
        brandingService = new BrandingService(repository, properties);
    }

    @Test
    void getBranding_whenNothingConfigured_returnsDefaultPorturl() {
        when(repository.findById(BrandingSettings.SINGLETON_ID)).thenReturn(Optional.empty());

        Branding branding = brandingService.getBranding();

        assertEquals("porturl", branding.getName());
        assertNull(branding.getLogo());
        assertNull(branding.getLogoUrl());
        assertEquals(false, branding.getCustomized());
        assertEquals("porturl", branding.getDefaultName());
        assertNull(branding.getDefaultLogoUrl());
        assertNull(branding.getColorSource());
        assertNull(branding.getPredefinedPalette());
        assertNull(branding.getCustomColor());
        assertEquals(true, branding.getAllowUserColorOverride());
    }

    @Test
    void getBranding_whenEnvConfigured_usesEnvDefaultsIncludingColorScheme() {
        properties.getBranding().setName("friehome");
        properties.getBranding().setLogo("custom-logo.png");
        properties.getBranding().setColorSource("predefined");
        properties.getBranding().setPredefinedPalette("ocean");
        properties.getBranding().setAllowUserColorOverride(false);
        when(repository.findById(BrandingSettings.SINGLETON_ID)).thenReturn(Optional.empty());

        Branding branding = brandingService.getBranding();

        assertEquals("friehome", branding.getName());
        assertEquals("custom-logo.png", branding.getLogo());
        assertEquals("/api/images/custom-logo.png", branding.getLogoUrl());
        assertEquals(false, branding.getCustomized());
        assertEquals("friehome", branding.getDefaultName());
        assertEquals("/api/images/custom-logo.png", branding.getDefaultLogoUrl());
        assertEquals(Branding.ColorSourceEnum.PREDEFINED, branding.getColorSource());
        assertEquals("Ocean", branding.getPredefinedPalette());
        assertNull(branding.getCustomColor());
        assertEquals(false, branding.getAllowUserColorOverride());
    }

    @Test
    void getBranding_whenDbOverridesEnv_prefersDbValues() {
        properties.getBranding().setName("env-name");
        properties.getBranding().setLogo("https://example.com/env.svg");
        properties.getBranding().setColorSource("predefined");
        properties.getBranding().setPredefinedPalette("Forest");

        BrandingSettings stored = new BrandingSettings(
                BrandingSettings.SINGLETON_ID,
                "friehome",
                "uploaded.svg",
                "custom",
                null,
                "#0ea5e9",
                false
        );
        when(repository.findById(BrandingSettings.SINGLETON_ID)).thenReturn(Optional.of(stored));

        Branding branding = brandingService.getBranding();

        assertEquals("friehome", branding.getName());
        assertEquals("uploaded.svg", branding.getLogo());
        assertEquals("/api/images/uploaded.svg", branding.getLogoUrl());
        assertEquals(true, branding.getCustomized());
        assertEquals("env-name", branding.getDefaultName());
        assertEquals("https://example.com/env.svg", branding.getDefaultLogoUrl());
        assertEquals(Branding.ColorSourceEnum.CUSTOM, branding.getColorSource());
        assertNull(branding.getPredefinedPalette());
        assertEquals("#0EA5E9", branding.getCustomColor());
        assertEquals(false, branding.getAllowUserColorOverride());
    }

    @Test
    void updateBranding_withCustomColorAndOverrideDisabled_savesNormalizedValues() {
        properties.getBranding().setLogo("https://example.com/env.svg");
        when(repository.findById(BrandingSettings.SINGLETON_ID)).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        BrandingUpdateRequest req = new BrandingUpdateRequest();
        req.setName("  My Home  ");
        req.setLogo(null);
        req.setColorSource("custom");
        req.setCustomColor("#0f8");
        req.setAllowUserColorOverride(false);

        Branding result = brandingService.updateBranding(req);

        ArgumentCaptor<BrandingSettings> captor = ArgumentCaptor.forClass(BrandingSettings.class);
        verify(repository).save(captor.capture());
        assertEquals("My Home", captor.getValue().getAppName());
        assertEquals("", captor.getValue().getLogo());
        assertEquals("custom", captor.getValue().getColorSource());
        assertEquals("#00FF88", captor.getValue().getCustomColor());
        assertEquals(false, captor.getValue().getAllowUserColorOverride());

        assertEquals("My Home", result.getName());
        assertNull(result.getLogo());
        assertNull(result.getLogoUrl());
        assertEquals(Branding.ColorSourceEnum.CUSTOM, result.getColorSource());
        assertEquals("#00FF88", result.getCustomColor());
        assertEquals(false, result.getAllowUserColorOverride());
        assertEquals(true, result.getCustomized());
    }

    @Test
    void resetBranding_deletesOverrideAndRevertsToEnvDefaults() {
        properties.getBranding().setName("friehome");
        properties.getBranding().setLogo("https://example.com/logo.png");
        properties.getBranding().setColorSource("predefined");
        properties.getBranding().setPredefinedPalette("Rose");

        Branding result = brandingService.resetBranding();

        verify(repository).deleteById(BrandingSettings.SINGLETON_ID);
        assertEquals("friehome", result.getName());
        assertEquals("https://example.com/logo.png", result.getLogoUrl());
        assertEquals(Branding.ColorSourceEnum.PREDEFINED, result.getColorSource());
        assertEquals("Rose", result.getPredefinedPalette());
        assertEquals(true, result.getAllowUserColorOverride());
        assertEquals(false, result.getCustomized());
    }

    @Test
    void getActiveStoredLogoFilename_returnsOnlyLocalFilenames() {
        when(repository.findById(BrandingSettings.SINGLETON_ID))
                .thenReturn(Optional.of(new BrandingSettings(BrandingSettings.SINGLETON_ID, null, "abc.png", null, null, null, null)));
        assertEquals(Optional.of("abc.png"), brandingService.getActiveStoredLogoFilename());

        when(repository.findById(BrandingSettings.SINGLETON_ID))
                .thenReturn(Optional.of(new BrandingSettings(BrandingSettings.SINGLETON_ID, null, "https://example.com/a.png", null, null, null, null)));
        assertEquals(Optional.empty(), brandingService.getActiveStoredLogoFilename());
    }
}
