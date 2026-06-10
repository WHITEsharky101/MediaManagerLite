package ru.whitesharky.mediamanagerlite.service.media;

import net.bramp.ffmpeg.shared.CodecType;
import org.springframework.transaction.annotation.Transactional;
import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.domain.codec.Codec;
import ru.whitesharky.mediamanagerlite.domain.media.*;

import java.util.List;

public interface MediaService {
    List<Media> findAllMedia();

    List<Media> findAllMediaWithLatestSeason();

    Codec findOrCreateCodecByNameAndType(String name, CodecType type);

    void saveCodec(Codec codec);

    Media findOrCreateMedia(String mediaName, String cleanName, Category category);

    Media findOrCreateMedia(MediaDto mediaDto);

    void saveMedia(Media media);

    void saveMedia(MediaDto mediaDto);

    MediaFile createMediaFile(String name, MediaSeason season);

    MediaFile createMediaFile(String name, String originalName, String torrentHash, MediaSeason season);

    void deleteAllMedia();

    List<Codec> findAllAudioCodecs();

    List<Codec> findAllVideoCodecs();

    List<Dub> getSeasonDubs(Media media, int season);

    int getLastSeason(Media media);
}
