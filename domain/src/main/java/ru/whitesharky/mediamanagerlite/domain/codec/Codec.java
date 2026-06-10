package ru.whitesharky.mediamanagerlite.domain.codec;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import net.bramp.ffmpeg.shared.CodecType;
import org.hibernate.Hibernate;
import org.hibernate.annotations.NaturalId;

import java.util.Objects;

@Setter
@Getter
@Entity
@Table(name = "codecs", indexes = {
        @Index(name = "idx_codec_naturalid", columnList = "name, type", unique = true)
})
public class Codec {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "codec_seq")
    @SequenceGenerator(name = "codec_seq", sequenceName = "codec_seq", allocationSize = 10)
    private Long id;
    @NaturalId
    private String name;
    @Enumerated(EnumType.ORDINAL)
    @NaturalId
    private CodecType type;

    public Codec() {}
    public Codec(String name) {
        this.name = name;
    }

    public Codec(String name, CodecType type) {
        this.name = name;
        this.type = type;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, type);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || Hibernate.getClass(this) != Hibernate.getClass(obj)) return false;

        Codec compCodec = (Codec) obj;
        return Objects.equals(name, compCodec.name) && Objects.equals(type, compCodec.type);
    }
}
