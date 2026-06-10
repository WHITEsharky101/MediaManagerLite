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
@Table(name = "dubs")
public class Dub {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "dub_seq")
    @SequenceGenerator(name = "dub_seq", sequenceName = "dub_seq", allocationSize = 10)
    private Long id;
    @NaturalId(mutable = true)
    @Column(unique = true)
    private String name;
    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;
    @Column(name = "hide")
    private boolean hide;

    public Dub() {};

    public Dub(String name) {
        this.name = name;
        this.hide = true;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || Hibernate.getClass(this) != Hibernate.getClass(obj)) return false;

        Dub compDub = (Dub) obj;
        return Objects.equals(name, compDub.name);
    }
}
