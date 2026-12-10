package org.friesoft.porturl.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.friesoft.porturl.api.RestoreCredentialApi;
import org.friesoft.porturl.dto.RestoreCredentialAuthenticationRequest;
import org.friesoft.porturl.dto.RestoreCredentialOptionsResponse;
import org.friesoft.porturl.dto.RestoreCredentialRegistrationRequest;
import org.friesoft.porturl.dto.RestoreCredentialRegistrationResponse;
import org.friesoft.porturl.dto.RestoreCredentialRevokeRequest;
import org.friesoft.porturl.dto.RestoredSessionRefreshRequest;
import org.friesoft.porturl.dto.RestoredSessionResponse;
import org.friesoft.porturl.service.RestoreCredentialService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@RestController
public class RestoreCredentialController extends BaseController implements RestoreCredentialApi {

    private final RestoreCredentialService restoreCredentialService;

    public RestoreCredentialController(RestoreCredentialService restoreCredentialService) {
        this.restoreCredentialService = restoreCredentialService;
    }

    @Override
    public ResponseEntity<RestoreCredentialOptionsResponse> getRestoreCredentialRegistrationOptions() {
        return ResponseEntity.ok(restoreCredentialService.createRegistrationOptions(resolveRequestHost()));
    }

    @Override
    public ResponseEntity<RestoreCredentialRegistrationResponse> verifyRestoreCredentialRegistration(
            RestoreCredentialRegistrationRequest request
    ) {
        return ResponseEntity.ok(restoreCredentialService.verifyRegistration(request.getRegistrationResponseJson()));
    }

    @Override
    public ResponseEntity<RestoreCredentialOptionsResponse> getRestoreCredentialAuthenticationOptions() {
        return ResponseEntity.ok(restoreCredentialService.createAuthenticationOptions(resolveRequestHost()));
    }

    @Override
    public ResponseEntity<RestoredSessionResponse> verifyRestoreCredentialAuthentication(
            RestoreCredentialAuthenticationRequest request
    ) {
        return ResponseEntity.ok(restoreCredentialService.verifyAuthentication(request.getAuthenticationResponseJson()));
    }

    @Override
    public ResponseEntity<RestoredSessionResponse> refreshRestoredSession(
            RestoredSessionRefreshRequest request
    ) {
        return ResponseEntity.ok(restoreCredentialService.refreshRestoredSession(request.getRefreshToken()));
    }

    @Override
    public ResponseEntity<Void> revokeRestoreCredential(RestoreCredentialRevokeRequest request) {
        restoreCredentialService.revoke(
                request != null ? request.getCredentialId() : null,
                request != null ? request.getRefreshToken() : null
        );
        return ResponseEntity.noContent().build();
    }

    private String resolveRequestHost() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            if (request != null) {
                return request.getServerName();
            }
        }
        return null;
    }
}
