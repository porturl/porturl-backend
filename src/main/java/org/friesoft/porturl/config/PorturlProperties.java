package org.friesoft.porturl.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "porturl")
@Data
public class PorturlProperties {

    private final Cors cors = new Cors();
    private final Security security = new Security();
    private final Otel otel = new Otel();
    private Storage storage = new Storage();
    private CleanupProperties cleanup = new CleanupProperties();
    private Branding branding = new Branding();
    private Auth auth = new Auth();
    
    @NestedConfigurationProperty
    private Keycloak keycloak = new Keycloak();

    @Data
    public static class Cors {
        private List<String> allowedOrigins = Arrays.asList("http://localhost:4200");
    }

    @Data
    public static class Otel {
        private String alloyUrl = "http://localhost:4318";
    }

    @Data
    public static class Security {
        private boolean enabled = true;
        private boolean validateIssuer = true;
    }

    @Data
    public static class Storage {
        private String location;
        private StorageType type = StorageType.SQL;
        private String yamlPath = "config.yaml";
    }

    public enum StorageType {
        SQL,
        YAML
    }

    @Data
    public static class CleanupProperties {
        private boolean enabled = true;
        private String cron = "0 0 3 * * ?"; // Defaults to 3 AM every day
    }

    @Data
    public static class Branding {
        private String name;
        private String logo;
        private String colorSource;
        private String predefinedPalette;
        private String customColor;
        private boolean allowUserColorOverride = true;
    }

    @Data
    public static class Keycloak {
        private String realm;
        private String truststorePath;
        private String truststorePassword = "changeit";

        @NestedConfigurationProperty
        private Admin admin = new Admin();

        @NestedConfigurationProperty
        private Admin crossRealm = new Admin();

        @NestedConfigurationProperty
        private PasswordSetupEmail passwordSetupEmail = new PasswordSetupEmail();

        @Data
        public static class Admin {
            private String serverUrl;
            private String realm;
            private String clientId;
            private String clientSecret;
        }

        /**
         * Controls the Keycloak "execute actions" email (UPDATE_PASSWORD) sent to users
         * created through PortUrl so they can set their own password.
         */
        @Data
        public static class PasswordSetupEmail {
            /** Whether newly created users receive a password setup email from Keycloak. */
            private boolean enabled = true;
            /** Optional Keycloak client id used for the redirect after the password has been set. */
            private String clientId;
            /** Optional redirect URI after the password has been set (requires {@link #clientId}). */
            private String redirectUri;
            /** Optional link lifespan in seconds. When unset, the realm's default is used. */
            private Integer lifespan;
        }
    }

    /**
     * Restore Credentials require persistent SQL storage for enrollment records, refresh tokens,
     * and the signing key. When not explicitly configured, enable by default for SQL storage and
     * disable for YAML storage (which uses an in-memory database).
     */
    public boolean isRestoreCredentialsEnabled() {
        Boolean configured = auth.getRestoreCredentials().getEnabled();
        if (configured != null) {
            return configured;
        }
        return storage.getType() != StorageType.YAML;
    }

    @Data
    public static class Auth {
        @NestedConfigurationProperty
        private RestoreCredentials restoreCredentials = new RestoreCredentials();

        @Data
        public static class RestoreCredentials {
            private Boolean enabled;
            private String rpId;
            private String rpName = "PortUrl";
            private List<String> allowedOrigins = List.of();
            private int credentialTtlDays = 180;
            private int maxCredentialsPerUser = 10;
            private long accessTokenTtlSeconds = 900;
            private int refreshTokenTtlDays = 90;
        }
    }
}
