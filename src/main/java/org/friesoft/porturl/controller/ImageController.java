package org.friesoft.porturl.controller;

import org.friesoft.porturl.api.ImageApi;
import org.friesoft.porturl.dto.FaviconFetchRequest;
import org.friesoft.porturl.dto.IconCatalogEntry;
import org.friesoft.porturl.dto.IconFetchRequest;
import org.friesoft.porturl.dto.ImageUploadResponse;
import org.friesoft.porturl.service.FileStorageService;
import org.friesoft.porturl.service.IconDiscoveryService;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

@RestController
public class ImageController implements ImageApi {

    private final FileStorageService fileStorageService;
    private final IconDiscoveryService iconDiscoveryService;

    public ImageController(FileStorageService fileStorageService, IconDiscoveryService iconDiscoveryService) {
        this.fileStorageService = fileStorageService;
        this.iconDiscoveryService = iconDiscoveryService;
    }

    @Override
    public ResponseEntity<ImageUploadResponse> uploadImage(MultipartFile file) {
        String filename = fileStorageService.store(file);
        return ResponseEntity.ok(buildUploadResponse(filename));
    }

    @Override
    public ResponseEntity<List<IconCatalogEntry>> searchIcons(String q, Integer limit) {
        int effectiveLimit = limit != null ? limit : 24;
        return ResponseEntity.ok(iconDiscoveryService.searchIcons(q, effectiveLimit));
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ImageUploadResponse> fetchIconFromCatalog(IconFetchRequest iconFetchRequest) {
        String filename = iconDiscoveryService.fetchCatalogIcon(
                iconFetchRequest.getReference(),
                iconFetchRequest.getFormat()
        );
        return ResponseEntity.ok(buildUploadResponse(filename));
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ImageUploadResponse> fetchFaviconFromUrl(FaviconFetchRequest faviconFetchRequest) {
        String filename = iconDiscoveryService.fetchFaviconFromUrl(faviconFetchRequest.getUrl());
        return ResponseEntity.ok(buildUploadResponse(filename));
    }

    @Override
    public ResponseEntity<org.springframework.core.io.Resource> serveImage(String filename) {
        Path filePath = fileStorageService.load(filename);
        try {
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() || resource.isReadable()) {
                String contentType = resolveContentType(filePath, filename);
                return ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
                        .contentType(MediaType.parseMediaType(contentType))
                        .body(resource);
            } else {
                return ResponseEntity.notFound().build();
            }
        } catch (MalformedURLException e) {
            throw new RuntimeException("Error: " + e.getMessage());
        }
    }

    private ImageUploadResponse buildUploadResponse(String filename) {
        ImageUploadResponse response = new ImageUploadResponse();
        response.setFilename(filename);
        try {
            String url = ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/api/images/")
                    .path(filename)
                    .toUriString();
            response.setUrl(url);
        } catch (IllegalStateException ignored) {
            response.setUrl("/api/images/" + filename);
        }
        return response;
    }

    private String resolveContentType(Path filePath, String filename) {
        String lower = filename != null ? filename.toLowerCase(Locale.ROOT) : "";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".ico")) return "image/x-icon";

        try {
            String probed = Files.probeContentType(filePath);
            if (probed != null) {
                return probed;
            }
        } catch (IOException ignored) {
        }
        return "application/octet-stream";
    }
}
