package org.friesoft.porturl.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Singleton row storing the ES256 JWK keypair used to sign and validate PortUrl restored-session JWTs.
 */
@Entity
@Table(name = "restore_signing_key")
@Getter
@Setter
public class RestoreSigningKey {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(name = "key_id", nullable = false, length = 64)
    private String keyId;

    @Column(name = "jwk_json", nullable = false, columnDefinition = "TEXT")
    private String jwkJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
