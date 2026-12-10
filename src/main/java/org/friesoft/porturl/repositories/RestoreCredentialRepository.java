package org.friesoft.porturl.repositories;

import org.friesoft.porturl.entities.RestoreCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RestoreCredentialRepository extends JpaRepository<RestoreCredential, Long> {

    Optional<RestoreCredential> findByCredentialId(String credentialId);

    List<RestoreCredential> findByUserIdAndRevokedFalseOrderByLastUsedAtAsc(Long userId);

    void deleteByExpiresAtBefore(Instant cutoff);
}
