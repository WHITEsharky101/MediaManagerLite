package ru.whitesharky.mediamanagerlite.domain.media;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.Hibernate;
import org.hibernate.annotations.NaturalId;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Setter
@Getter
@Entity
@Table(name = "media", indexes = {
        @Index(name = "idx_media_name", columnList = "clean_name"),
        @Index(name = "idx_media_category", columnList = "category_id")
})
public class Media {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "media_seq")
    @SequenceGenerator(name = "media_seq", sequenceName = "media_seq", allocationSize = 50)
    private Long id;
    private String name;
    @NaturalId
    private String cleanName;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;
    @Lob
    private byte[] imageData;
    private Instant lastModified;
    @OneToMany(mappedBy = "media", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<MediaSeason> seasons = new HashSet<>();


    public Media() {}

    public Media(String name) {
        this.name = name;
    }

    public Media(String name, String cleanName, Category category) {
        this.name = name;
        this.cleanName = cleanName;
        this.category = category;
    }

    public String getImage() {
        if (imageData == null) return null;
        String s;
        byte[] encodeBase64 = Base64.getEncoder().encode(imageData);
        s = new String(encodeBase64, StandardCharsets.UTF_8);
        return s;
    }

    public void addMediaSeason(MediaSeason season) {
        seasons.add(season);
    }


    public void addMediaSeasons(Set<MediaSeason> seasons) {
        seasons.stream()
                .peek(season -> season.setMedia(this))
                .filter(season -> !this.getSeasons().contains(season))
                .forEach(this::addMediaSeason);
    }

    @Override
    public int hashCode() {
        return Objects.hash(cleanName, category);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || Hibernate.getClass(this) != Hibernate.getClass(obj)) return false;

        Media compMedia = (Media) obj;
        return Objects.equals(cleanName, compMedia.cleanName) && Objects.equals(category, compMedia.category);
    }
}
