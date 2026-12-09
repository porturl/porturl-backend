package org.friesoft.porturl.controller;

import org.friesoft.porturl.dto.Branding;
import org.friesoft.porturl.security.CustomGrantedAuthoritiesExtractor;
import org.friesoft.porturl.service.BrandingService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BrandingController.class)
class BrandingControllerTest {

    @TestConfiguration
    static class ControllerTestConfig {
        @Bean
        public BrandingService brandingService() {
            return Mockito.mock(BrandingService.class);
        }

        @Bean
        public CustomGrantedAuthoritiesExtractor customGrantedAuthoritiesExtractor() {
            return Mockito.mock(CustomGrantedAuthoritiesExtractor.class);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BrandingService brandingService;

    @Test
    void getBranding_returnsEffectiveBrandingWithoutAuth() throws Exception {
        Branding branding = new Branding();
        branding.setName("friehome");
        branding.setLogo("logo.svg");
        branding.setLogoUrl("http://localhost/api/images/logo.svg");
        branding.setCustomized(true);
        branding.setDefaultName("porturl");
        branding.setColorSource(Branding.ColorSourceEnum.PREDEFINED);
        branding.setPredefinedPalette("Ocean");
        branding.setAllowUserColorOverride(true);
        when(brandingService.getBranding()).thenReturn(branding);

        mockMvc.perform(get("/api/branding"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("friehome"))
                .andExpect(jsonPath("$.logo").value("logo.svg"))
                .andExpect(jsonPath("$.logoUrl").value("http://localhost/api/images/logo.svg"))
                .andExpect(jsonPath("$.customized").value(true));
    }
}
