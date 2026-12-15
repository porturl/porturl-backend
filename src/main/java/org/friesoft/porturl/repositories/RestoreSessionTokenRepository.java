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
    @Query("UPDATE RestoreSessionToken t SET t.revoked = true WHERE t.id = :id AND t.revoked = false AND t.expiresAt > :now")
    int markRevokedIfActive(@Param("id") Long id, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE RestoreSessionToken t SET t.revoked = true WHERE t.credentialId = :credentialId AND t.revoked = false")
    int revokeByCredentialId(@Param("credentialId") String credentialId);

    @Modifying
    @Query("UPDATE RestoreSessionToken t SET t.revoked = true WHERE t.credentialId = :credentialId AND t.enrollmentGeneration = :generation AND t.revoked = false")
    int revokeByCredentialIdAndEnrollmentGeneration(
            @Param("credentialId") String credentialId,
            @Param("generation") long generation
    );

    @Modifying
    @Query("UPDATE RestoreSessionToken t SET t.revoked = true WHERE t.revoked = false AND t.credentialId IN (SELECT c.credentialId FROM RestoreCredential c WHERE c.expiresAt < :cutoff)")
    int revokeTokensForExpiredCredentials(@Param("cutoff") Instant cutoff);

    void deleteByExpiresAtBefore(Instant cutoff);
}
