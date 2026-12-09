package org.friesoft.porturl.controller;

import org.friesoft.porturl.api.AdminApi;
import org.friesoft.porturl.dto.Branding;
import org.friesoft.porturl.dto.BrandingUpdateRequest;
import org.friesoft.porturl.dto.ExportData;
import org.friesoft.porturl.service.AdminService;
import org.friesoft.porturl.service.BrandingService;
import org.friesoft.porturl.service.UserLayoutService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminController implements AdminApi {

    private final AdminService adminService;
    private final UserLayoutService userLayoutService;
    private final BrandingService brandingService;

    public AdminController(AdminService adminService,
                           UserLayoutService userLayoutService,
                           BrandingService brandingService) {
        this.adminService = adminService;
        this.userLayoutService = userLayoutService;
        this.brandingService = brandingService;
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<Branding> updateBranding(BrandingUpdateRequest brandingUpdateRequest) {
        return ResponseEntity.ok(brandingService.updateBranding(brandingUpdateRequest));
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<Branding> resetBranding() {
        return ResponseEntity.ok(brandingService.resetBranding());
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ExportData> exportData() {
        return ResponseEntity.ok(adminService.exportData());
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<Void> importData(ExportData data) {
        Jwt principal = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        adminService.importData(data, principal);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<java.util.List<org.friesoft.porturl.dto.KeycloakClientDto>> scanRealmClients(String realm) {
        return ResponseEntity.ok(adminService.scanRealmForClients(realm));
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<java.util.List<String>> listRealms() {
        return ResponseEntity.ok(adminService.listRealms());
    }

    @Override
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<Void> saveLayoutAsGlobalDefault() {
        userLayoutService.saveCurrentAdminLayoutAsGlobalDefault();
        return ResponseEntity.noContent().build();
    }
}
