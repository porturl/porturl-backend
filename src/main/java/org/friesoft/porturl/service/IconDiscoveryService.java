package org.friesoft.porturl.service;

import org.friesoft.porturl.dto.IconCatalogEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class IconDiscoveryService {

    private static final Logger logger = LoggerFactory.getLogger(IconDiscoveryService.class);

    private static final String CDN_BASE = "https://cdn.jsdelivr.net/gh/selfhst/icons";
    private static final String RAW_BASE = "https://raw.githubusercontent.com/selfhst/icons/main";
    private static final Duration CATALOG_TTL = Duration.ofHours(24);
    private static final Duration ERROR_RETRY_TTL = Duration.ofMinutes(5);
    private static final int MAX_ICON_BYTES = 2 * 1024 * 1024;
    private static final int MAX_HTML_BYTES = 512 * 1024;
    private static final String USER_AGENT = "PortURL/1.0 (Homelab Dashboard Icon Fetcher)";

    private static final Pattern SAFE_REFERENCE_PATTERN = Pattern.compile("^[a-z0-9-]+$");
    private static final Pattern LINK_TAG_PATTERN = Pattern.compile("<link\\b([^>]*)/?>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR_PATTERN = Pattern.compile(
            "([a-zA-Z0-9_-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))"
    );
    private static final Pattern SIZE_PATTERN = Pattern.compile("(\\d+)x(\\d+)", Pattern.CASE_INSENSITIVE);

    private static final List<String> POPULAR_REFERENCES = List.of(
            "jellyfin", "plex", "grafana", "home-assistant", "proxmox",
            "portainer", "nextcloud", "immich", "synology", "github",
            "gitea", "gitlab", "vaultwarden", "pi-hole", "adguard-home",
            "nginx-proxy-manager", "traefik", "tailscale", "wireguard", "radarr",
            "sonarr", "paperless-ngx", "uptime-kuma", "truenas", "homebox",
            "qbittorrent", "emby", "navidrome", "audiobookshelf", "prometheus",
            "keycloak", "authentik", "docker", "kubernetes", "unraid",
            "opnsense", "pfsense", "frigate", "zigbee2mqtt", "nodered"
    );

    private final FileStorageService fileStorageService;
    private final JsonMapper jsonMapper;
    private final HttpClient publicHttpClient;
    private final HttpClient homelabHttpClient;

    private final Object catalogLock = new Object();
    private volatile List<CatalogRecord> cachedCatalog = List.of();
    private volatile Instant catalogExpiresAt = Instant.EPOCH;

    @Autowired
    public IconDiscoveryService(FileStorageService fileStorageService, JsonMapper jsonMapper) {
        this(fileStorageService, jsonMapper, buildPublicHttpClient(), buildHomelabHttpClient());
    }

    IconDiscoveryService(
            FileStorageService fileStorageService,
            JsonMapper jsonMapper,
            HttpClient publicHttpClient,
            HttpClient homelabHttpClient
    ) {
        this.fileStorageService = fileStorageService;
        this.jsonMapper = jsonMapper;
        this.publicHttpClient = publicHttpClient;
        this.homelabHttpClient = homelabHttpClient;
    }

    public List<IconCatalogEntry> searchIcons(String query, int limit) {
        int clampedLimit = Math.max(1, Math.min(limit, 100));
        List<CatalogRecord> catalog = getCatalog();
        if (catalog.isEmpty()) {
            return List.of();
        }

        if (query == null || query.isBlank()) {
            return defaultPopularResults(catalog, clampedLimit);
        }

        String normalized = query.trim().toLowerCase(Locale.ROOT);
        String slug = toSlug(normalized);
        String strippedAlpha = normalized.replaceAll("[^a-z]+", " ").trim();
        String strippedSlug = toSlug(strippedAlpha);
        List<String> tokens = Arrays.stream(normalized.split("[^a-z0-9]+"))
                .map(t -> t.replaceAll("\\d+$", ""))
                .filter(t -> t.length() >= 2)
                .distinct()
                .toList();

        List<ScoredRecord> scored = new ArrayList<>();
        for (CatalogRecord record : catalog) {
            int score = scoreRecord(record, normalized, slug, strippedSlug, tokens);
            if (score > 0) {
                scored.add(new ScoredRecord(record, score));
            }
        }

        scored.sort(Comparator.comparingInt(ScoredRecord::score).reversed()
                .thenComparing(s -> s.record().name(), String.CASE_INSENSITIVE_ORDER));

        return scored.stream()
                .limit(clampedLimit)
                .map(s -> toDto(s.record()))
                .toList();
    }

    public String fetchCatalogIcon(String reference, String preferredFormat) {
        if (reference == null || !SAFE_REFERENCE_PATTERN.matcher(reference).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid icon reference");
        }

        String format = normalizeFormat(preferredFormat);
        List<String> candidateUrls = List.of(
                CDN_BASE + "/" + format + "/" + reference + "." + format,
                RAW_BASE + "/" + format + "/" + reference + "." + format
        );

        for (String url : candidateUrls) {
            DownloadedImage downloaded = downloadImage(publicHttpClient, URI.create(url));
            if (downloaded != null) {
                String ext = downloaded.extension().isEmpty() ? format : downloaded.extension();
                String filename = UUID.randomUUID() + "." + ext;
                return fileStorageService.storeBytes(downloaded.bytes(), filename);
            }
        }

        // If PNG failed, try SVG fallback
        if (!"svg".equals(format)) {
            DownloadedImage svgFallback = downloadImage(
                    publicHttpClient,
                    URI.create(CDN_BASE + "/svg/" + reference + ".svg")
            );
            if (svgFallback != null) {
                String filename = UUID.randomUUID() + ".svg";
                return fileStorageService.storeBytes(svgFallback.bytes(), filename);
            }
        }

        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Icon not found in catalog: " + reference);
    }

    public String fetchFaviconFromUrl(String rawUrl) {
        URI targetUri = parseTargetUri(rawUrl);
        List<IconCandidate> candidates = discoverIconCandidates(targetUri);

        for (IconCandidate candidate : candidates) {
            DownloadedImage image = candidate.url().startsWith("data:")
                    ? decodeDataUri(candidate.url())
                    : downloadImage(homelabHttpClient, resolveSafeUri(targetUri, candidate.url()));
            if (image != null) {
                String ext = image.extension().isEmpty() ? "png" : image.extension();
                String filename = UUID.randomUUID() + "." + ext;
                return fileStorageService.storeBytes(image.bytes(), filename);
            }
        }

        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No usable favicon found at " + targetUri);
    }

    // --- Catalog Loading & Scoring ---

    void seedCatalogForTest(List<CatalogRecord> records) {
        this.cachedCatalog = List.copyOf(records);
        this.catalogExpiresAt = Instant.now().plus(CATALOG_TTL);
    }

    private List<CatalogRecord> getCatalog() {
        Instant now = Instant.now();
        if (now.isBefore(catalogExpiresAt) && !cachedCatalog.isEmpty()) {
            return cachedCatalog;
        }
        synchronized (catalogLock) {
            if (Instant.now().isBefore(catalogExpiresAt) && !cachedCatalog.isEmpty()) {
                return cachedCatalog;
            }
            List<CatalogRecord> fetched = fetchRemoteCatalog();
            if (!fetched.isEmpty()) {
                cachedCatalog = fetched;
                catalogExpiresAt = Instant.now().plus(CATALOG_TTL);
            } else {
                catalogExpiresAt = Instant.now().plus(ERROR_RETRY_TTL);
            }
            return cachedCatalog;
        }
    }

    private List<CatalogRecord> fetchRemoteCatalog() {
        for (String url : List.of(CDN_BASE + "/index.json", RAW_BASE + "/index.json")) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(10))
                        .header("User-Agent", USER_AGENT)
                        .GET()
                        .build();
                HttpResponse<byte[]> response = publicHttpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() == 200 && response.body() != null && response.body().length > 0) {
                    return parseCatalogJson(response.body());
                }
            } catch (Exception e) {
                logger.warn("Failed to load selfh.st icon index from {}: {}", url, e.getMessage());
            }
        }
        return List.of();
    }

    List<CatalogRecord> parseCatalogJson(byte[] jsonBytes) {
        try {
            JsonNode root = jsonMapper.readTree(jsonBytes);
            if (!root.isArray()) {
                return List.of();
            }
            List<CatalogRecord> records = new ArrayList<>();
            for (JsonNode item : root) {
                String name = item.path("Name").asString("");
                String reference = item.path("Reference").asString("").toLowerCase(Locale.ROOT);
                if (name.isBlank() || reference.isBlank() || !SAFE_REFERENCE_PATTERN.matcher(reference).matches()) {
                    continue;
                }
                boolean hasPng = "Yes".equalsIgnoreCase(item.path("PNG").asString(""));
                boolean hasSvg = "Yes".equalsIgnoreCase(item.path("SVG").asString(""));
                if (!hasPng && !hasSvg) {
                    continue;
                }
                String format = hasPng ? "png" : "svg";
                String category = item.path("Category").asString("");
                String tags = item.path("Tags").asString("");
                records.add(new CatalogRecord(
                        reference,
                        name,
                        name.toLowerCase(Locale.ROOT),
                        tags.toLowerCase(Locale.ROOT),
                        category,
                        format
                ));
            }
            return List.copyOf(records);
        } catch (Exception e) {
            logger.warn("Failed to parse selfh.st icon index JSON: {}", e.getMessage());
            return List.of();
        }
    }

    private List<IconCatalogEntry> defaultPopularResults(List<CatalogRecord> catalog, int limit) {
        Map<String, CatalogRecord> byRef = new HashMap<>(catalog.size());
        for (CatalogRecord r : catalog) {
            byRef.put(r.reference(), r);
        }
        List<IconCatalogEntry> results = new ArrayList<>(limit);
        Set<String> seen = new HashSet<>();
        for (String ref : POPULAR_REFERENCES) {
            CatalogRecord rec = byRef.get(ref);
            if (rec != null && seen.add(ref)) {
                results.add(toDto(rec));
                if (results.size() >= limit) {
                    return results;
                }
            }
        }
        for (CatalogRecord rec : catalog) {
            if (seen.add(rec.reference())) {
                results.add(toDto(rec));
                if (results.size() >= limit) {
                    break;
                }
            }
        }
        return results;
    }

    private int scoreRecord(
            CatalogRecord record,
            String normalized,
            String slug,
            String strippedSlug,
            List<String> tokens
    ) {
        String ref = record.reference();
        String nameLower = record.nameLower();

        if (ref.equals(slug) || nameLower.equals(normalized)) {
            return 1000;
        }
        if (!strippedSlug.isEmpty() && (ref.equals(strippedSlug) || toSlug(nameLower).equals(strippedSlug))) {
            return 920;
        }
        if (ref.startsWith(slug) || nameLower.startsWith(normalized)) {
            return 750;
        }
        if (!strippedSlug.isEmpty() && (ref.startsWith(strippedSlug) || nameLower.startsWith(strippedSlug))) {
            return 680;
        }
        if (ref.contains(slug) || nameLower.contains(normalized)) {
            return 520;
        }

        int tokenScore = 0;
        for (String token : tokens) {
            if (ref.equals(token) || nameLower.equals(token)) {
                tokenScore = Math.max(tokenScore, 620);
            } else if (ref.startsWith(token) || nameLower.startsWith(token)) {
                tokenScore = Math.max(tokenScore, 420);
            } else if (ref.contains(token) || nameLower.contains(token)) {
                tokenScore = Math.max(tokenScore, 260);
            } else if (!record.tagsLower().isEmpty() && record.tagsLower().contains(token)) {
                tokenScore = Math.max(tokenScore, 160);
            }
        }
        return tokenScore;
    }

    private IconCatalogEntry toDto(CatalogRecord record) {
        IconCatalogEntry dto = new IconCatalogEntry();
        dto.setReference(record.reference());
        dto.setName(record.name());
        dto.setFormat(record.format());
        dto.setCategory(record.category());
        dto.setPreviewUrl(CDN_BASE + "/" + record.format() + "/" + record.reference() + "." + record.format());
        return dto;
    }

    // --- Favicon / Touch-Icon Discovery ---

    private URI parseTargetUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL is required");
        }
        String trimmed = rawUrl.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "https://" + trimmed;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) || uri.getHost() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid HTTP/HTTPS URL");
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid URL format");
        }
    }

    List<IconCandidate> discoverIconCandidates(URI targetUri) {
        List<IconCandidate> candidates = new ArrayList<>();
        URI effectiveBase = targetUri;

        try {
            HttpRequest req = HttpRequest.newBuilder(targetUri)
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = homelabHttpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (response.uri() != null) {
                effectiveBase = response.uri();
            }
            if (response.statusCode() >= 200 && response.statusCode() < 400 && response.body() != null) {
                byte[] htmlBytes = readBounded(response.body(), MAX_HTML_BYTES);
                String html = new String(htmlBytes, StandardCharsets.UTF_8);
                parseHtmlCandidates(html, effectiveBase, candidates);
            }
        } catch (Exception e) {
            logger.debug("Could not fetch HTML from {} for favicon discovery: {}", targetUri, e.getMessage());
        }

        // Always append conventional fallback paths
        URI origin = originUri(effectiveBase);
        candidates.add(new IconCandidate(origin.resolve("/apple-touch-icon.png").toString(), 40));
        candidates.add(new IconCandidate(origin.resolve("/favicon.svg").toString(), 35));
        candidates.add(new IconCandidate(origin.resolve("/favicon.png").toString(), 30));
        candidates.add(new IconCandidate(origin.resolve("/favicon.ico").toString(), 10));

        // Sort highest priority first & deduplicate URLs
        candidates.sort(Comparator.comparingInt(IconCandidate::priority).reversed());
        LinkedHashMap<String, IconCandidate> deduped = new LinkedHashMap<>();
        for (IconCandidate c : candidates) {
            deduped.putIfAbsent(c.url(), c);
        }
        return new ArrayList<>(deduped.values());
    }

    void parseHtmlCandidates(String html, URI baseUri, List<IconCandidate> candidates) {
        Matcher linkMatcher = LINK_TAG_PATTERN.matcher(html);
        String manifestHref = null;

        while (linkMatcher.find()) {
            String attrsRaw = linkMatcher.group(1);
            Map<String, String> attrs = parseAttributes(attrsRaw);
            String rel = attrs.getOrDefault("rel", "").toLowerCase(Locale.ROOT);
            String href = attrs.get("href");
            if (href == null || href.isBlank()) {
                continue;
            }

            if (rel.contains("manifest") && manifestHref == null) {
                manifestHref = href;
                continue;
            }

            if (rel.contains("apple-touch-icon")) {
                int sizeScore = parseMaxDimension(attrs.get("sizes"));
                candidates.add(new IconCandidate(resolveHref(baseUri, href), 200 + sizeScore));
            } else if (rel.contains("icon")) {
                int sizeScore = parseMaxDimension(attrs.get("sizes"));
                String type = attrs.getOrDefault("type", "").toLowerCase(Locale.ROOT);
                boolean isSvg = type.contains("svg") || href.toLowerCase(Locale.ROOT).endsWith(".svg");
                boolean isPng = type.contains("png") || href.toLowerCase(Locale.ROOT).endsWith(".png");
                int basePriority = isSvg ? 180 : (isPng ? 140 : 80);
                candidates.add(new IconCandidate(resolveHref(baseUri, href), basePriority + sizeScore));
            }
        }

        if (manifestHref != null) {
            URI manifestUri = resolveSafeUri(baseUri, manifestHref);
            if (manifestUri != null) {
                parseWebManifestCandidates(manifestUri, candidates);
            }
        }
    }

    private void parseWebManifestCandidates(URI manifestUri, List<IconCandidate> candidates) {
        try {
            HttpRequest req = HttpRequest.newBuilder(manifestUri)
                    .timeout(Duration.ofSeconds(5))
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<InputStream> response = homelabHttpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() == 200 && response.body() != null) {
                byte[] manifestBytes = readBounded(response.body(), 128 * 1024);
                JsonNode root = jsonMapper.readTree(manifestBytes);
                JsonNode icons = root.path("icons");
                if (icons.isArray()) {
                    for (JsonNode icon : icons) {
                        String src = icon.path("src").asString("");
                        if (!src.isBlank()) {
                            int sizeScore = parseMaxDimension(icon.path("sizes").asString(""));
                            candidates.add(new IconCandidate(resolveHref(manifestUri, src), 190 + sizeScore));
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.debug("Failed to parse web manifest {}: {}", manifestUri, e.getMessage());
        }
    }

    private DownloadedImage downloadImage(HttpClient client, URI uri) {
        if (uri == null) {
            return null;
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "image/png,image/svg+xml,image/webp,image/*,*/*;q=0.5")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200 || response.body() == null) {
                return null;
            }
            byte[] bytes = readBounded(response.body(), MAX_ICON_BYTES + 1);
            if (bytes.length == 0 || bytes.length > MAX_ICON_BYTES) {
                return null;
            }
            String contentType = response.headers().firstValue("content-type").orElse("");
            String ext = detectImageExtension(bytes, contentType, uri.getPath());
            if (ext == null) {
                return null;
            }
            return new DownloadedImage(bytes, ext);
        } catch (Exception e) {
            logger.debug("Failed to download image from {}: {}", uri, e.getMessage());
            return null;
        }
    }

    DownloadedImage decodeDataUri(String dataUri) {
        int commaIdx = dataUri.indexOf(',');
        if (commaIdx < 0) {
            return null;
        }
        String header = dataUri.substring(5, commaIdx).toLowerCase(Locale.ROOT);
        String payload = dataUri.substring(commaIdx + 1);
        try {
            byte[] bytes = header.contains(";base64")
                    ? Base64.getDecoder().decode(payload.replaceAll("\\s+", ""))
                    : java.net.URLDecoder.decode(payload, StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_8);
            if (bytes.length == 0 || bytes.length > MAX_ICON_BYTES) {
                return null;
            }
            String ext = detectImageExtension(bytes, header, "");
            return ext != null ? new DownloadedImage(bytes, ext) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Validates that downloaded bytes actually represent an image (rejecting HTML error/login pages).
     */
    static String detectImageExtension(byte[] bytes, String contentType, String path) {
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return "png";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (bytes.length >= 6 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') {
            return "gif";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        if (bytes.length >= 4 && bytes[0] == 0x00 && bytes[1] == 0x00 && bytes[2] == 0x01 && bytes[3] == 0x00) {
            return "ico";
        }
        // Check SVG text header
        String prefix = new String(bytes, 0, Math.min(bytes.length, 512), StandardCharsets.UTF_8).trim()
                .toLowerCase(Locale.ROOT);
        if (prefix.contains("<svg")) {
            return "svg";
        }
        // Reject obvious HTML/JSON pages
        if (prefix.startsWith("<!doctype") || prefix.startsWith("<html") || prefix.startsWith("{")) {
            return null;
        }
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (ct.contains("image/png")) return "png";
        if (ct.contains("image/svg")) return "svg";
        if (ct.contains("image/webp")) return "webp";
        if (ct.contains("image/jpeg")) return "jpg";
        if (ct.contains("image/x-icon") || ct.contains("image/vnd.microsoft.icon")) return "ico";
        if (path != null && path.toLowerCase(Locale.ROOT).endsWith(".ico") && ct.startsWith("image/")) {
            return "ico";
        }
        return null;
    }

    private static Map<String, String> parseAttributes(String attrsRaw) {
        Map<String, String> map = new HashMap<>();
        Matcher matcher = ATTR_PATTERN.matcher(attrsRaw);
        while (matcher.find()) {
            String key = matcher.group(1).toLowerCase(Locale.ROOT);
            String val = matcher.group(2) != null ? matcher.group(2)
                    : (matcher.group(3) != null ? matcher.group(3) : matcher.group(4));
            if (val != null) {
                map.put(key, val.trim());
            }
        }
        return map;
    }

    private static int parseMaxDimension(String sizesAttr) {
        if (sizesAttr == null || sizesAttr.isBlank()) {
            return 0;
        }
        if ("any".equalsIgnoreCase(sizesAttr.trim())) {
            return 256;
        }
        int best = 0;
        Matcher m = SIZE_PATTERN.matcher(sizesAttr);
        while (m.find()) {
            try {
                int w = Integer.parseInt(m.group(1));
                int h = Integer.parseInt(m.group(2));
                best = Math.max(best, Math.min(Math.max(w, h), 512));
            } catch (NumberFormatException ignored) {
            }
        }
        return best;
    }

    private static String resolveHref(URI base, String href) {
        if (href.startsWith("data:")) {
            return href;
        }
        URI resolved = resolveSafeUri(base, href);
        return resolved != null ? resolved.toString() : href;
    }

    private static URI resolveSafeUri(URI base, String href) {
        try {
            URI resolved = base.resolve(href.trim());
            String scheme = resolved.getScheme();
            if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                return resolved;
            }
            return null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static URI originUri(URI uri) {
        StringBuilder sb = new StringBuilder();
        sb.append(uri.getScheme()).append("://").append(uri.getHost());
        if (uri.getPort() != -1) {
            sb.append(":").append(uri.getPort());
        }
        sb.append("/");
        return URI.create(sb.toString());
    }

    private static byte[] readBounded(InputStream input, int maxBytes) throws IOException {
        try (InputStream in = input) {
            return in.readNBytes(maxBytes);
        }
    }

    private static String normalizeFormat(String format) {
        if (format == null || format.isBlank()) {
            return "png";
        }
        String lower = format.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "png", "svg", "webp" -> lower;
            default -> "png";
        };
    }

    private static String toSlug(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }

    private static HttpClient buildPublicHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    private static HttpClient buildHomelabHttpClient() {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL);
        try {
            TrustManager[] trustAll = new TrustManager[]{
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public X509Certificate[] getAcceptedIssuers() {
                            return new X509Certificate[0];
                        }
                    }
            };
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustAll, new SecureRandom());
            builder.sslContext(sslContext);
        } catch (Exception e) {
            logger.debug("Falling back to default SSLContext for homelab icon fetcher: {}", e.getMessage());
        }
        return builder.build();
    }

    record CatalogRecord(
            String reference,
            String name,
            String nameLower,
            String tagsLower,
            String category,
            String format
    ) {}

    private record ScoredRecord(CatalogRecord record, int score) {}

    record IconCandidate(String url, int priority) {}

    record DownloadedImage(byte[] bytes, String extension) {}
}
