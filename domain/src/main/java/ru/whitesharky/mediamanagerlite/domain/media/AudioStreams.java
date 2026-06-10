package ru.whitesharky.mediamanagerlite.domain.media;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import ru.whitesharky.mediamanagerlite.domain.codec.Codec;

@Getter
@Setter
@Entity
@Table(name = "audio_streams")
public class AudioStreams {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "file_audio_seq")
    @SequenceGenerator(name = "file_audio_seq", sequenceName = "file_audio_seq", allocationSize = 500)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Codec codec;
    private Integer streamIndex;
    private String streamName;
    private String streamLanguage;
    private Integer audioChannels;
    @ManyToOne(fetch = FetchType.LAZY)
    private MediaFile mediaFile;
}
