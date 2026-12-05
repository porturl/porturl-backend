package org.friesoft.porturl.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user_category_preference")
@Getter
@Setter
@NoArgsConstructor
public class UserCategoryPreference {

    @EmbeddedId
    private UserCategoryPreferenceId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("userId")
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("categoryId")
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "application_sort_mode", nullable = true)
    private Category.SortMode applicationSortMode;

    public UserCategoryPreference(User user, Category category, Integer sortOrder, Category.SortMode applicationSortMode) {
        this.id = new UserCategoryPreferenceId(user.getId(), category.getId());
        this.user = user;
        this.category = category;
        this.sortOrder = sortOrder != null ? sortOrder : 0;
        this.applicationSortMode = applicationSortMode;
    }
}
