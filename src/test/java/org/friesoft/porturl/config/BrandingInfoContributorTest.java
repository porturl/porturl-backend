package org.friesoft.porturl.config;

import org.friesoft.porturl.dto.Branding;
import org.friesoft.porturl.service.BrandingService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.info.Info;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BrandingInfoContributorTest {

    @Test
    @SuppressWarnings("unchecked")
    void contribute_includesNameLogoAndColorScheme() {
        BrandingService brandingService = mock(BrandingService.class);
        Branding branding = new Branding();
        branding.setName("friehome");
        branding.setLogo("logo.png");
        branding.setLogoUrl("https://api.friehome.net/api/images/logo.png");
        branding.setColorSource(Branding.ColorSourceEnum.PREDEFINED);
        branding.setPredefinedPalette("Ocean");
        branding.setAllowUserColorOverride(false);
        when(brandingService.getBranding()).thenReturn(branding);

        BrandingInfoContributor contributor = new BrandingInfoContributor(brandingService);
        Info.Builder builder = new Info.Builder();
        contributor.contribute(builder);

        Map<String, Object> details = (Map<String, Object>) builder.build().getDetails().get("branding");
        assertNotNull(details);
        assertEquals("friehome", details.get("name"));
        assertEquals("logo.png", details.get("logo"));
        assertEquals("https://api.friehome.net/api/images/logo.png", details.get("logoUrl"));
        assertEquals("predefined", details.get("colorSource"));
        assertEquals("Ocean", details.get("predefinedPalette"));
        assertEquals(false, details.get("allowUserColorOverride"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void contribute_omitsOptionalFieldsWhenUnset() {
        BrandingService brandingService = mock(BrandingService.class);
        Branding branding = new Branding();
        branding.setName("porturl");
        branding.setAllowUserColorOverride(true);
        when(brandingService.getBranding()).thenReturn(branding);

        BrandingInfoContributor contributor = new BrandingInfoContributor(brandingService);
        Info.Builder builder = new Info.Builder();
        contributor.contribute(builder);

        Map<String, Object> details = (Map<String, Object>) builder.build().getDetails().get("branding");
        assertNotNull(details);
        assertEquals("porturl", details.get("name"));
        assertEquals(true, details.get("allowUserColorOverride"));
        assertFalse(details.containsKey("logo"));
        assertFalse(details.containsKey("logoUrl"));
        assertFalse(details.containsKey("colorSource"));
    }
}
