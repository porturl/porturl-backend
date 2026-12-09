package org.friesoft.porturl.controller;

import org.friesoft.porturl.api.BrandingApi;
import org.friesoft.porturl.dto.Branding;
import org.friesoft.porturl.service.BrandingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BrandingController implements BrandingApi {

    private final BrandingService brandingService;

    public BrandingController(BrandingService brandingService) {
        this.brandingService = brandingService;
    }

    @Override
    public ResponseEntity<Branding> getBranding() {
        return ResponseEntity.ok(brandingService.getBranding());
    }
}
