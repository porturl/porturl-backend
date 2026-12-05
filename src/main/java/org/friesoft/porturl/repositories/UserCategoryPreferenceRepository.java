package org.friesoft.porturl.repositories;

import org.friesoft.porturl.entities.UserCategoryPreference;
import org.friesoft.porturl.entities.UserCategoryPreferenceId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserCategoryPreferenceRepository extends JpaRepository<UserCategoryPreference, UserCategoryPreferenceId> {

    @Query("SELECT p FROM UserCategoryPreference p WHERE p.id.userId = :userId ORDER BY p.sortOrder ASC, p.id.categoryId ASC")
    List<UserCategoryPreference> findByUserIdOrderBySortOrderAsc(@Param("userId") Long userId);

    Optional<UserCategoryPreference> findByIdUserIdAndIdCategoryId(Long userId, Long categoryId);

    @Query("SELECT MAX(p.sortOrder) FROM UserCategoryPreference p WHERE p.id.userId = :userId")
    Integer findMaxSortOrderByUserId(@Param("userId") Long userId);

    void deleteByIdUserId(Long userId);

    void deleteByIdCategoryId(Long categoryId);
}
