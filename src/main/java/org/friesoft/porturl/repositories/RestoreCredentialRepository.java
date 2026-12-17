package org.friesoft.porturl.repositories;

import jakarta.persistence.LockModeType;
import org.friesoft.porturl.entities.RestoreCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RestoreCredentialRepository extends JpaRepository<RestoreCredential, Long> {

    Optional<RestoreCredential> findByCredentialId(String credentialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM RestoreCredential c WHERE c.credentialId = :credentialId")
    Optional<RestoreCredential> findByCredentialIdForUpdate(@Param("credentialId") String credentialId);

    List<RestoreCredential> findByUserIdAndRevokedFalseOrderByLastUsedAtAsc(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM RestoreCredential c WHERE c.user.id = :userId AND c.revoked = false ORDER BY c.credentialId ASC")
    List<RestoreCredential> findActiveByUserIdForUpdateOrderByCredentialIdAsc(@Param("userId") Long userId);

    @Query("SELECT c.credentialId FROM RestoreCredential c WHERE c.user.id = :userId AND c.expiresAt < :cutoff")
    List<String> findCredentialIdsByUserIdAndExpiresAtBefore(
            @Param("userId") Long userId,
            @Param("cutoff") Instant cutoff
    );

    @Query("SELECT c.credentialId FROM RestoreCredential c WHERE c.expiresAt < :cutoff")
    List<String> findCredentialIdsByExpiresAtBefore(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("DELETE FROM RestoreCredential c WHERE c.expiresAt < :cutoff")
    void deleteByExpiresAtBefore(@Param("cutoff") Instant cutoff);
}
