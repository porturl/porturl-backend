package org.friesoft.porturl.config;

import org.friesoft.porturl.dto.Branding;
import org.friesoft.porturl.service.BrandingService;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class BrandingInfoContributor implements InfoContributor {

    private final BrandingService brandingService;

    public BrandingInfoContributor(BrandingService brandingService) {
        this.brandingService = brandingService;
    }

    @Override
    public void contribute(Info.Builder builder) {
        Branding branding = brandingService.getBranding();
        Map<String, Object> brandingDetails = new LinkedHashMap<>();
        brandingDetails.put("name", branding.getName());
        if (branding.getLogo() != null) {
            brandingDetails.put("logo", branding.getLogo());
        }
        if (branding.getLogoUrl() != null) {
            brandingDetails.put("logoUrl", branding.getLogoUrl());
        }
        if (branding.getColorSource() != null) {
            brandingDetails.put("colorSource", branding.getColorSource().getValue());
        }
        if (branding.getPredefinedPalette() != null) {
            brandingDetails.put("predefinedPalette", branding.getPredefinedPalette());
        }
        if (branding.getCustomColor() != null) {
            brandingDetails.put("customColor", branding.getCustomColor());
        }
        brandingDetails.put("allowUserColorOverride",
                branding.getAllowUserColorOverride() == null || branding.getAllowUserColorOverride());
        builder.withDetail("branding", brandingDetails);
    }
}
