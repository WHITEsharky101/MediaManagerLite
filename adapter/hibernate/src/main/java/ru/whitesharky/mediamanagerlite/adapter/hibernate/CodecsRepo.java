package ru.whitesharky.mediamanagerlite.adapter.hibernate;

import net.bramp.ffmpeg.shared.CodecType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.whitesharky.mediamanagerlite.domain.codec.Codec;

import java.util.List;
import java.util.Optional;

public interface CodecsRepo extends JpaRepository<Codec, Long> {
    Optional<Codec> findByNameIgnoreCaseAndType(String name, CodecType codecType);
    @Query(value="SELECT * FROM codecs WHERE type = 0", nativeQuery = true)
    List<Codec> findAllVideoCodecs();
    @Query(value="SELECT * FROM codecs WHERE type = 1", nativeQuery = true)
    List<Codec> findAllAudioCodecs();
}
