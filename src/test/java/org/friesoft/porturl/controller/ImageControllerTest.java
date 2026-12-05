package org.friesoft.porturl.controller;

import org.friesoft.porturl.dto.IconCatalogEntry;
import org.friesoft.porturl.security.CustomGrantedAuthoritiesExtractor;
import org.friesoft.porturl.service.FileStorageService;
import org.friesoft.porturl.service.IconDiscoveryService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ImageController.class)
class ImageControllerTest {

    @TestConfiguration
    static class ControllerTestConfig {
        @Bean
        public FileStorageService fileStorageService() {
            return Mockito.mock(FileStorageService.class);
        }

        @Bean
        public IconDiscoveryService iconDiscoveryService() {
            return Mockito.mock(IconDiscoveryService.class);
        }

        @Bean
        public CustomGrantedAuthoritiesExtractor customGrantedAuthoritiesExtractor() {
            return Mockito.mock(CustomGrantedAuthoritiesExtractor.class);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FileStorageService fileStorageService;

    @Autowired
    private IconDiscoveryService iconDiscoveryService;

    @Test
    void getImage_returnsNotFoundWhenMissing() throws Exception {
        Path mockPath = Paths.get("src/test/resources/test.png");
        when(fileStorageService.load(anyString())).thenReturn(mockPath);

        mockMvc.perform(get("/api/images/test.png")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void searchIcons_returnsCatalogMatches() throws Exception {
        IconCatalogEntry entry = new IconCatalogEntry();
        entry.setReference("jellyfin");
        entry.setName("Jellyfin");
        entry.setFormat("png");
        entry.setPreviewUrl("https://cdn.jsdelivr.net/gh/selfhst/icons/png/jellyfin.png");
        when(iconDiscoveryService.searchIcons(eq("jelly"), eq(10))).thenReturn(List.of(entry));

        mockMvc.perform(get("/api/images/icons/search")
                .param("q", "jelly")
                .param("limit", "10")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reference").value("jellyfin"))
                .andExpect(jsonPath("$[0].name").value("Jellyfin"));
    }

    @Test
    void fetchCatalogIcon_storesAndReturnsFilenameAndUrl() throws Exception {
        when(iconDiscoveryService.fetchCatalogIcon(eq("jellyfin"), eq("png"))).thenReturn("abc-123.png");

        mockMvc.perform(post("/api/images/fetch-icon")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"jellyfin\",\"format\":\"png\"}")
                .with(csrf())
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename").value("abc-123.png"))
                .andExpect(jsonPath("$.url").value("http://localhost/api/images/abc-123.png"));
    }

    @Test
    void fetchFavicon_storesAndReturnsFilenameAndUrl() throws Exception {
        when(iconDiscoveryService.fetchFaviconFromUrl(eq("https://grafana.local"))).thenReturn("fav-456.png");

        mockMvc.perform(post("/api/images/fetch-favicon")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://grafana.local\"}")
                .with(csrf())
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename").value("fav-456.png"))
                .andExpect(jsonPath("$.url").value("http://localhost/api/images/fav-456.png"));
    }
}
