package ru.whitesharky.mediamanagerlite.domain.media;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.Hibernate;
import org.hibernate.annotations.NaturalId;
import ru.whitesharky.mediamanagerlite.domain.codec.Codec;

import java.time.Instant;
import java.util.*;

@Setter
@Getter
@Entity
@Table(name = "media_file", indexes = {
        @Index(name = "idx_mediafile_torrenthash", columnList = "torrent_hash"),
        @Index(name = "idx_mediafile_season", columnList = "media_season_id"),
})
public class MediaFile {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "media_file_seq")
    @SequenceGenerator(name = "media_file_seq", sequenceName = "media_file_seq", allocationSize = 500)
    private Long id;
    private String name;
    private long fileSize;
    private String originalTorrentName;
    private String torrentHash;
    private Instant lastModified;
    @ManyToOne(fetch = FetchType.LAZY)
    private Codec videoCodec;
    @OneToMany(mappedBy = "mediaFile", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<AudioStreams> audioStreams = new HashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    private MediaSeason mediaSeason;

    public void addAudioStream(AudioStreams audioStream) {
        audioStreams.add(audioStream);
        audioStream.setMediaFile(this);
    }


    public void addAudioStreams(Set<AudioStreams> audioStreams) {
        audioStreams.stream()
                .filter(audio -> !this.getAudioStreams().contains(audio)).forEach(this::addAudioStream);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, mediaSeason);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || Hibernate.getClass(this) != Hibernate.getClass(obj)) return false;

        MediaFile compFile = (MediaFile) obj;
        return Objects.equals(name, compFile.name) && Objects.equals(mediaSeason, compFile.mediaSeason);
    }
}
