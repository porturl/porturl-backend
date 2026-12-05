package org.friesoft.porturl.repositories;

import org.friesoft.porturl.entities.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findAllByOrderBySortOrderAscIdAsc();

    List<Category> findByOwnerIsNullOrderBySortOrderAscIdAsc();

    @Query("SELECT c FROM Category c WHERE c.owner IS NULL OR c.owner.id = :userId ORDER BY c.sortOrder ASC, c.id ASC")
    List<Category> findAccessibleByUser(@Param("userId") Long userId);

    Optional<Category> findByNameAndOwnerIsNull(String name);

    Optional<Category> findByNameAndOwnerId(String name, Long ownerId);

    @Query("SELECT MAX(c.sortOrder) FROM Category c WHERE c.owner IS NULL")
    Integer findMaxGlobalSortOrder();

    @Query("SELECT MAX(c.sortOrder) FROM Category c WHERE c.owner.id = :userId")
    Integer findMaxPersonalSortOrder(@Param("userId") Long userId);
}
