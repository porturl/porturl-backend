package org.friesoft.porturl.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Entity
@Table(name = "branding_settings")
@NoArgsConstructor
@AllArgsConstructor
public class BrandingSettings {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(name = "app_name", length = 255)
    private String appName;

    @Column(name = "logo", length = 512)
    private String logo;

    @Column(name = "color_source", length = 32)
    private String colorSource;

    @Column(name = "predefined_palette", length = 64)
    private String predefinedPalette;

    @Column(name = "custom_color", length = 16)
    private String customColor;

    @Column(name = "allow_user_color_override")
    private Boolean allowUserColorOverride;
}
