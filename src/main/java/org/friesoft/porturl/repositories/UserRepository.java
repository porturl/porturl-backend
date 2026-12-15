package org.friesoft.porturl.repositories;

import jakarta.persistence.LockModeType;
import org.friesoft.porturl.entities.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    interface UserIdentityProjection {
        String getProviderUserId();
        String getEmail();
    }

    Optional<User> findByProviderUserId(String providerUserId);
    Optional<User> findByEmail(String email);
    Optional<User> findByUsername(String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    /**
     * Executes a fresh SQL SELECT (bypassing Hibernate's L1 entity cache) to read the current
     * committed providerUserId and email of a user.
     */
    @Query("SELECT u.providerUserId AS providerUserId, u.email AS email FROM User u WHERE u.id = :id")
    Optional<UserIdentityProjection> findCurrentIdentityById(@Param("id") Long id);
}
