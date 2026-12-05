package org.friesoft.porturl.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user_application_placement")
@Getter
@Setter
@NoArgsConstructor
public class UserApplicationPlacement {

    @EmbeddedId
    private UserApplicationPlacementId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("userId")
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("categoryId")
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("applicationId")
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    public UserApplicationPlacement(User user, Category category, Application application, Integer sortOrder) {
        this.id = new UserApplicationPlacementId(user.getId(), category.getId(), application.getId());
        this.user = user;
        this.category = category;
        this.application = application;
        this.sortOrder = sortOrder != null ? sortOrder : 0;
    }
}
