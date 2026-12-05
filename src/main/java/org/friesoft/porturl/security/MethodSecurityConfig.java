package org.friesoft.porturl.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@Configuration
@EnableMethodSecurity(prePostEnabled = true)
@ConditionalOnProperty(name = "porturl.security.enabled", havingValue = "true", matchIfMissing = true)
public class MethodSecurityConfig {
}
