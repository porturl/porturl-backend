package org.friesoft.porturl.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Stores a system-managed Android Credential Manager Restore Credential public key.
 * Tagged with {@code credentialType = "RESTORE_KEY"} to distinguish it from user-managed passkeys.
 */
@Entity
@Table(name = "restore_credential")
@Getter
@Setter
public class RestoreCredential {

    public static final String TYPE_RESTORE_KEY = "RESTORE_KEY";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "credential_id", nullable = false, unique = true, length = 512)
    private String credentialId;

    @Column(name = "user_handle", nullable = false, length = 128)
    private String userHandle;

    @Column(name = "public_key_spki", nullable = false, columnDefinition = "TEXT")
    private String publicKeySpki;

    @Column(name = "public_key_alg", nullable = false)
    private int publicKeyAlg;

    @Column(name = "rp_id", nullable = false, length = 255)
    private String rpId;

    @Column(name = "origin", nullable = false, length = 255)
    private String origin;

    @Column(name = "sign_count", nullable = false)
    private long signCount = 0L;

    @Column(name = "credential_type", nullable = false, length = 32)
    private String credentialType = TYPE_RESTORE_KEY;

    @Column(name = "enrollment_roles_snapshot", columnDefinition = "TEXT")
    private String enrollmentRolesSnapshot;

    @Column(name = "roles_snapshot", columnDefinition = "TEXT")
    private String rolesSnapshot;

    @Column(name = "enrollment_id", nullable = false, length = 64)
    private String enrollmentId = java.util.UUID.randomUUID().toString();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked", nullable = false)
    private boolean revoked = false;

    @Column(name = "revoked_at")
    private Instant revokedAt;
}
