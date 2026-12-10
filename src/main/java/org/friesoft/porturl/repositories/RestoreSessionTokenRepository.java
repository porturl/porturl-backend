package org.friesoft.porturl.repositories;

import org.friesoft.porturl.entities.RestoreSessionToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RestoreSessionTokenRepository extends JpaRepository<RestoreSessionToken, Long> {

    Optional<RestoreSessionToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE RestoreSessionToken t SET t.revoked = true WHERE t.credentialId = :credentialId AND t.revoked = false")
    int revokeByCredentialId(@Param("credentialId") String credentialId);

    void deleteByExpiresAtBefore(Instant cutoff);
}
