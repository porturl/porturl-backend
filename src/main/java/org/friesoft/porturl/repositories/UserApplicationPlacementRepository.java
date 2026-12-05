package org.friesoft.porturl.repositories;

import org.friesoft.porturl.entities.UserApplicationPlacement;
import org.friesoft.porturl.entities.UserApplicationPlacementId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserApplicationPlacementRepository extends JpaRepository<UserApplicationPlacement, UserApplicationPlacementId> {

    @Query("SELECT p FROM UserApplicationPlacement p JOIN FETCH p.category JOIN FETCH p.application WHERE p.id.userId = :userId ORDER BY p.id.categoryId ASC, p.sortOrder ASC, p.id.applicationId ASC")
    List<UserApplicationPlacement> findByUserIdWithDetails(@Param("userId") Long userId);

    @Query("SELECT p FROM UserApplicationPlacement p JOIN FETCH p.application WHERE p.id.userId = :userId AND p.id.categoryId = :categoryId ORDER BY p.sortOrder ASC, p.id.applicationId ASC")
    List<UserApplicationPlacement> findByUserIdAndCategoryIdOrderBySortOrderAsc(@Param("userId") Long userId, @Param("categoryId") Long categoryId);

    @Query("SELECT p FROM UserApplicationPlacement p WHERE p.id.userId = :userId AND p.id.applicationId = :applicationId")
    List<UserApplicationPlacement> findByUserIdAndApplicationId(@Param("userId") Long userId, @Param("applicationId") Long applicationId);

    boolean existsByIdUserIdAndIdApplicationId(Long userId, Long applicationId);

    @Query("SELECT MAX(p.sortOrder) FROM UserApplicationPlacement p WHERE p.id.userId = :userId AND p.id.categoryId = :categoryId")
    Integer findMaxSortOrder(@Param("userId") Long userId, @Param("categoryId") Long categoryId);

    void deleteByIdUserId(Long userId);

    void deleteByIdCategoryId(Long categoryId);

    void deleteByIdApplicationId(Long applicationId);

    void deleteByIdUserIdAndIdCategoryIdAndIdApplicationId(Long userId, Long categoryId, Long applicationId);
}
