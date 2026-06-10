package ru.whitesharky.mediamanagerlite.domain.media;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.Hibernate;
import org.hibernate.annotations.NaturalId;

import java.util.Objects;

@Setter
@Getter
@Entity
@Table(name = "categories")
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "cat_seq")
    @SequenceGenerator(name = "cat_seq", sequenceName = "cat_seq", allocationSize = 5)
    private Long id;

    @NaturalId(mutable = true)
    @Column(unique = true)
    private String name;
    @Enumerated(EnumType.STRING)
    private CategoryType categoryType;

    public Category() {}

    public Category(String name) {
        this.name = name;
    }

    public Category(String name, CategoryType type) {
        this.name = name;
        this.categoryType = type;
    }

    @Override
    public int hashCode() {
        return Objects.hash(categoryType, name);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || Hibernate.getClass(this) != Hibernate.getClass(obj)) return false;

        Category compCategory = (Category) obj;
        return Objects.equals(categoryType, compCategory.categoryType) && Objects.equals(name, compCategory.name);
    }
}