package org.friesoft.porturl.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "application_category_link")
@Getter
@Setter
@NoArgsConstructor
public class ApplicationCategoryLink {

    @EmbeddedId
    private ApplicationCategoryLinkId id;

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

    public ApplicationCategoryLink(Category category, Application application, Integer sortOrder) {
        this.id = new ApplicationCategoryLinkId(category.getId(), application.getId());
        this.category = category;
        this.application = application;
        this.sortOrder = sortOrder != null ? sortOrder : 0;
    }
}
