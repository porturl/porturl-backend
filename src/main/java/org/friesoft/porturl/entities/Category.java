package org.friesoft.porturl.entities;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

@Data
@Entity
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class Category {

    public enum SortMode {
        CUSTOM, // Sort by explicit sortOrder
        ALPHABETICAL // Sort alphabetically by application name
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, name = "sort_order")
    private Integer sortOrder = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SortMode applicationSortMode = SortMode.ALPHABETICAL;

    /**
     * An optional description for the category, which can be displayed as a
     * tooltip.
     */
    @Column(nullable = true, length = 512)
    private String description;

    /**
     * When null, this is a global (admin-managed) category.
     * When non-null, this is a personal category owned by a specific user.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id", nullable = true)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private User owner;

    @Transient
    public boolean isPersonal() {
        return owner != null;
    }
}
