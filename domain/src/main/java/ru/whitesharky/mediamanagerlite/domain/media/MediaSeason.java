package ru.whitesharky.mediamanagerlite.domain.media;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.Hibernate;

import java.time.Instant;
import java.util.*;

@Setter
@Getter
@Entity
@Table(name = "media_seasons", indexes = {
        @Index(name = "idx_media_season", columnList = "season_num"),
        @Index(name = "idx_media_id", columnList = "media_id"),
})
public class MediaSeason {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "season_seq")
    @SequenceGenerator(name = "season_seq", sequenceName = "season_seq", allocationSize = 50)
    private Long id;
    private Integer seasonNum;
    private boolean isHideFromScan;
    private Instant lastModified;
    @ManyToOne(fetch = FetchType.LAZY)
    private Media media;
    @ManyToMany
    @OrderColumn(name = "dub_order")
    @JoinTable(
            name = "season_dub",
            joinColumns = @JoinColumn(name = "season_id"),
            inverseJoinColumns = @JoinColumn(name = "dub_id"),
            uniqueConstraints = {
                    @UniqueConstraint(columnNames = {"season_id", "dub_id"})
            }
    )
    private List<Dub> dubs = new ArrayList<>();
    @OneToMany(mappedBy = "mediaSeason", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<MediaFile> mediaFiles = new HashSet<>();

    public MediaSeason() {}

    public MediaSeason(int seasonNum, List<Dub> dubs, boolean hidden) {
        this.seasonNum = seasonNum;
        this.dubs = dubs;
        this.isHideFromScan = hidden;
    }

    public MediaSeason(Media media, int seasonNum, List<Dub> dubs, boolean hidden) {
        this.media = media;
        this.seasonNum = seasonNum;
        this.dubs = dubs;
        this.isHideFromScan = hidden;
    }

    public void addMediaFile(MediaFile mediaFile) {
        mediaFiles.add(mediaFile);
    }


    public void addMediaFiles(Set<MediaFile> mediaFiles) {
        mediaFiles.stream()
                .peek(mediaFile -> mediaFile.setMediaSeason(this))
                .filter(file -> !this.getMediaFiles().contains(file)).forEach(this::addMediaFile);
    }

    @Override
    public int hashCode() {
        return Objects.hash(media, seasonNum, dubs);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || Hibernate.getClass(this) != Hibernate.getClass(obj)) return false;

        MediaSeason compSeason = (MediaSeason) obj;
        return Objects.equals(seasonNum, compSeason.seasonNum)
                && Objects.equals(media, compSeason.media)
                && Objects.equals(dubs, compSeason.dubs);
    }
}
