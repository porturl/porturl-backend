package org.friesoft.porturl.repositories;

import org.friesoft.porturl.entities.ApplicationCategoryLink;
import org.friesoft.porturl.entities.ApplicationCategoryLinkId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ApplicationCategoryLinkRepository extends JpaRepository<ApplicationCategoryLink, ApplicationCategoryLinkId> {

    @Query("SELECT l FROM ApplicationCategoryLink l JOIN FETCH l.application WHERE l.id.categoryId = :categoryId ORDER BY l.sortOrder ASC, l.id.applicationId ASC")
    List<ApplicationCategoryLink> findByCategoryIdOrderBySortOrderAsc(@Param("categoryId") Long categoryId);

    @Query("SELECT l FROM ApplicationCategoryLink l JOIN FETCH l.category WHERE l.id.applicationId = :applicationId ORDER BY l.category.sortOrder ASC, l.id.categoryId ASC")
    List<ApplicationCategoryLink> findByApplicationId(@Param("applicationId") Long applicationId);

    @Query("SELECT l FROM ApplicationCategoryLink l JOIN FETCH l.category JOIN FETCH l.application ORDER BY l.id.categoryId ASC, l.sortOrder ASC, l.id.applicationId ASC")
    List<ApplicationCategoryLink> findAllWithCategoryAndApplication();

    @Query("SELECT l FROM ApplicationCategoryLink l JOIN FETCH l.category WHERE l.id.applicationId IN :applicationIds")
    List<ApplicationCategoryLink> findByApplicationIdIn(@Param("applicationIds") Collection<Long> applicationIds);

    Optional<ApplicationCategoryLink> findByIdCategoryIdAndIdApplicationId(Long categoryId, Long applicationId);

    @Query("SELECT MAX(l.sortOrder) FROM ApplicationCategoryLink l WHERE l.id.categoryId = :categoryId")
    Integer findMaxSortOrderByCategoryId(@Param("categoryId") Long categoryId);

    void deleteByIdCategoryId(Long categoryId);

    void deleteByIdApplicationId(Long applicationId);

    void deleteByIdCategoryIdAndIdApplicationId(Long categoryId, Long applicationId);
}
