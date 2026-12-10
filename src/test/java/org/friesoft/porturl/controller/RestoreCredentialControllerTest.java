package org.friesoft.porturl.controller;

import org.friesoft.porturl.dto.RestoreCredentialOptionsResponse;
import org.friesoft.porturl.dto.RestoreCredentialRegistrationResponse;
import org.friesoft.porturl.dto.RestoredSessionResponse;
import org.friesoft.porturl.security.CustomGrantedAuthoritiesExtractor;
import org.friesoft.porturl.service.RestoreCredentialService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RestoreCredentialController.class)
class RestoreCredentialControllerTest {

    @TestConfiguration
    static class ControllerTestConfig {
        @Bean
        public RestoreCredentialService restoreCredentialService() {
            return Mockito.mock(RestoreCredentialService.class);
        }

        @Bean
        public CustomGrantedAuthoritiesExtractor customGrantedAuthoritiesExtractor() {
            return Mockito.mock(CustomGrantedAuthoritiesExtractor.class);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RestoreCredentialService restoreCredentialService;

    @Test
    void authenticationOptions_isAccessibleWithoutAuth() throws Exception {
        RestoreCredentialOptionsResponse resp = new RestoreCredentialOptionsResponse();
        resp.setOptionsJson("{\"challenge\":\"abc\",\"rpId\":\"localhost\",\"allowCredentials\":[]}");
        when(restoreCredentialService.createAuthenticationOptions(any())).thenReturn(resp);

        mockMvc.perform(post("/api/auth/restore-credential/authentication/options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionsJson").value(resp.getOptionsJson()));
    }

    @Test
    void registrationOptions_requiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/auth/restore-credential/registration/options"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationEndpoints_succeedWhenAuthenticated() throws Exception {
        RestoreCredentialOptionsResponse opts = new RestoreCredentialOptionsResponse();
        opts.setOptionsJson("{\"challenge\":\"xyz\"}");
        when(restoreCredentialService.createRegistrationOptions(any())).thenReturn(opts);

        mockMvc.perform(post("/api/auth/restore-credential/registration/options")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionsJson").value("{\"challenge\":\"xyz\"}"));

        RestoreCredentialRegistrationResponse regResp = new RestoreCredentialRegistrationResponse();
        regResp.setCredentialId("cred-1");
        when(restoreCredentialService.verifyRegistration(eq("{\"id\":\"cred-1\"}"))).thenReturn(regResp);

        mockMvc.perform(post("/api/auth/restore-credential/registration/verify")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registrationResponseJson\":\"{\\\"id\\\":\\\"cred-1\\\"}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialId").value("cred-1"));
    }

    @Test
    void authenticationVerifyRefreshAndRevoke_areAccessibleWithoutAuth() throws Exception {
        RestoredSessionResponse session = new RestoredSessionResponse();
        session.setAccessToken("jwt-access");
        session.setRefreshToken("rt-1");
        session.setTokenType("Bearer");
        session.setExpiresIn(900L);
        session.setCredentialId("cred-1");
        when(restoreCredentialService.verifyAuthentication(any())).thenReturn(session);
        when(restoreCredentialService.refreshRestoredSession("rt-1")).thenReturn(session);

        mockMvc.perform(post("/api/auth/restore-credential/authentication/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authenticationResponseJson\":\"{}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-access"));

        mockMvc.perform(post("/api/auth/restore-credential/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"rt-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value("rt-1"));

        mockMvc.perform(post("/api/auth/restore-credential/revoke")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialId\":\"cred-1\",\"refreshToken\":\"rt-1\"}"))
                .andExpect(status().isNoContent());

        verify(restoreCredentialService).revoke("cred-1", "rt-1");
    }
}
