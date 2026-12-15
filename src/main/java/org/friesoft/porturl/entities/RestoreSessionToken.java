package org.friesoft.porturl.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Stores SHA-256 hashes of rotating refresh tokens issued after Restore Credential verification.
 */
@Entity
@Table(name = "restore_session_token")
@Getter
@Setter
public class RestoreSessionToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "credential_id", length = 512)
    private String credentialId;

    @Column(name = "enrollment_generation", nullable = false)
    private long enrollmentGeneration = 1L;

    @Column(name = "token_hash", nullable = false, unique = true, length = 128)
    private String tokenHash;

    @Column(name = "roles_snapshot", columnDefinition = "TEXT")
    private String rolesSnapshot;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked", nullable = false)
    private boolean revoked = false;
}
