package org.friesoft.porturl.service;

import org.friesoft.porturl.dto.IconCatalogEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IconDiscoveryServiceTest {

    private FileStorageService fileStorageService;
    private IconDiscoveryService service;

    @BeforeEach
    void setUp() {
        fileStorageService = Mockito.mock(FileStorageService.class);
        service = new IconDiscoveryService(fileStorageService, JsonMapper.builder().build());
        service.seedCatalogForTest(List.of(
                new IconDiscoveryService.CatalogRecord("jellyfin", "Jellyfin", "jellyfin", "media streaming", "Self-Hosted", "png"),
                new IconDiscoveryService.CatalogRecord("grafana", "Grafana", "grafana", "monitoring metrics", "Self-Hosted", "png"),
                new IconDiscoveryService.CatalogRecord("synology", "Synology", "synology", "nas storage", "Self-Hosted", "png"),
                new IconDiscoveryService.CatalogRecord("github", "GitHub", "github", "git code", "Development", "png"),
                new IconDiscoveryService.CatalogRecord("home-assistant", "Home Assistant", "home assistant", "smarthome iot", "Self-Hosted", "png")
        ));
    }

    @Test
    void searchIcons_matchesExactPrefixAndStrippedNames() {
        List<IconCatalogEntry> githubMatch = service.searchIcons("GitHub31", 10);
        assertFalse(githubMatch.isEmpty());
        assertEquals("github", githubMatch.getFirst().getReference());

        List<IconCatalogEntry> synologyMatch = service.searchIcons("Synology NAS", 10);
        assertFalse(synologyMatch.isEmpty());
        assertEquals("synology", synologyMatch.getFirst().getReference());

        List<IconCatalogEntry> popular = service.searchIcons("", 3);
        assertEquals(3, popular.size());
        assertEquals("jellyfin", popular.getFirst().getReference());
    }

    @Test
    void parseCatalogJson_filtersValidEntries() {
        String sample = """
                [
                  {"Name":"Jellyfin","Reference":"jellyfin","PNG":"Yes","SVG":"Yes","Category":"Self-Hosted","Tags":"media"},
                  {"Name":"Bad","Reference":"../evil","PNG":"Yes","SVG":"Yes"},
                  {"Name":"SvgOnly","Reference":"svg-only","PNG":"No","SVG":"Yes","Category":"Tools"}
                ]
                """;
        List<IconDiscoveryService.CatalogRecord> parsed = service.parseCatalogJson(sample.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, parsed.size());
        assertEquals("png", parsed.get(0).format());
        assertEquals("svg", parsed.get(1).format());
    }

    @Test
    void parseHtmlCandidates_prioritizesAppleTouchIconAndLargerSizes() {
        String html = """
                <html><head>
                  <link rel="icon" href="/favicon.ico" sizes="16x16">
                  <link rel="apple-touch-icon" sizes="180x180" href="/apple-touch-icon.png">
                  <link rel="icon" type="image/svg+xml" href="/logo.svg">
                </head></html>
                """;
        List<IconDiscoveryService.IconCandidate> candidates = new ArrayList<>();
        service.parseHtmlCandidates(html, URI.create("https://app.home.arpa/"), candidates);
        candidates.sort((a, b) -> Integer.compare(b.priority(), a.priority()));

        assertEquals(3, candidates.size());
        assertEquals("https://app.home.arpa/apple-touch-icon.png", candidates.getFirst().url());
    }

    @Test
    void detectImageExtension_validatesMagicBytesAndRejectsHtml() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        assertEquals("png", IconDiscoveryService.detectImageExtension(pngHeader, "", ""));

        byte[] svgBytes = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8);
        assertEquals("svg", IconDiscoveryService.detectImageExtension(svgBytes, "image/svg+xml", ""));

        byte[] htmlBytes = "<!DOCTYPE html><html><body>404</body></html>".getBytes(StandardCharsets.UTF_8);
        assertNull(IconDiscoveryService.detectImageExtension(htmlBytes, "text/html", "/favicon.ico"));
    }

    @Test
    void fetchCatalogIcon_rejectsInvalidReference() {
        assertThrows(ResponseStatusException.class, () -> service.fetchCatalogIcon("../etc/passwd", "png"));
    }

    @Test
    void decodeDataUri_decodesBase64Svg() {
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>";
        String encoded = java.util.Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
        IconDiscoveryService.DownloadedImage img = service.decodeDataUri("data:image/svg+xml;base64," + encoded);
        assertNotNull(img);
        assertEquals("svg", img.extension());
    }
}
