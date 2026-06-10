package ru.whitesharky.mediamanagerlite.service.media;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bramp.ffmpeg.shared.CodecType;
import org.hibernate.TransientObjectException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.adapter.hibernate.*;
import ru.whitesharky.mediamanagerlite.domain.codec.Codec;
import ru.whitesharky.mediamanagerlite.domain.media.*;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private final MediaRepo mediaRepository;
    private final MediaSeasonRepo mediaSeasonRepository;
    private final MediaFileRepo mediaFileRepository;
    private final CodecsRepo codecRepository;

    private static final String MAIN_VIDEO_REGEX = "^(?!.*[/\\\\]).*\\.(mkv|mp4|avi|wmv|mov)$";

    @Override
    public List<Media> findAllMedia() {
        return mediaRepository.findAll();
    }

    @Override
    public List<Media> findAllMediaWithLatestSeason() {
        return mediaRepository.findAllMediaWithLatestSeason();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Codec findOrCreateCodecByNameAndType(String name, CodecType type) {
        Codec codec = codecRepository.findByNameIgnoreCaseAndType(name.trim(), type).orElse(new Codec(name.trim(), type));
        if (codec.getId()==null) {
            try {
                saveCodec(codec);
            } catch (DataIntegrityViolationException ex) {
                log.warn("Codec {} already exist, trying to find", codec.getName(), ex);
                return findOrCreateCodecByNameAndType(codec.getName(), type);
            }
        }
        return codec;
    }

    @Override
    public void saveCodec(Codec codec) {
        codecRepository.saveAndFlush(codec);
    }

    @Override
    public Media findOrCreateMedia(String mediaName, String cleanName, Category category) {
        return mediaRepository.findByCleanNameAndCategory(cleanName, category)
                .orElse(new Media(mediaName, cleanName, category));
    }

    @Override
    public Media findOrCreateMedia(MediaDto mediaDto) {
        return mediaRepository.findByCleanNameAndCategory(mediaDto.getCleanName(), mediaDto.getCategory()).orElse(new Media(
                mediaDto.getName().trim(),
                mediaDto.getCleanName(),
                mediaDto.getCategory()
        ));
    }

    @Override
    public void saveMedia(MediaDto mediaDto) {
        Media media = mapDtoToMedia(mediaDto);
        saveMedia(media);
    }

    @Override
    public void saveMedia(Media media) {
        try {
            if (media.getId() == null) mediaRepository.save(media);
        } catch (UnsupportedOperationException | TransientObjectException ex) {
            log.error("Error saving media: {}", media.getName(), ex);
        } catch (Exception ex) {
            log.error("Unexpected error saving media: {}", media.getName(), ex);
        }
    }

    private Media mapDtoToMedia(MediaDto mediaDto) {
        Media media = new Media();
        try {
            media = findOrCreateMedia(mediaDto);
        } catch (Exception ex) {
            log.error("Error creating media:", ex);
        }

        if (mediaDto.getFileRenameMap()!=null) {
            media.addMediaSeason(extractSeasonFromDto(mediaDto, media));
        }
        if (mediaDto.getSeasons()!=null) {
            try {
                media.addMediaSeasons(new HashSet<>(mediaDto.getSeasons()));
            } catch (Exception ex) {
                log.error("Error mapping media: {}", media.getName(), ex);
            }

        }
        return media;
    }

    private MediaSeason extractSeasonFromDto(MediaDto dto, Media media) {
        MediaSeason season = new MediaSeason();
        season.setSeasonNum(dto.getSeasons().getFirst().getSeasonNum());
        season.setDubs(dto.getSeasons().getFirst().getDubs());
        season.setHideFromScan(dto.isHideFromScan());
        season.setMedia(media);

        HashSet<MediaFile> mediaFiles = new HashSet<>();
        for (Map.Entry<String, String> renameEntry : dto.getFileRenameMap().entrySet()) {
            if (renameEntry.getValue().matches(MAIN_VIDEO_REGEX)) {
                mediaFiles.add(createMediaFile(renameEntry.getValue(), renameEntry.getKey(), dto.getTorrentHash(), season));
            }
        }

        Set<MediaSeason> dbSeasons = media.getSeasons();
        if (dbSeasons.contains(season)) {
            season = dbSeasons.stream()
                    .filter(season::equals)
                    .findFirst()
                    .orElseThrow();
        }
        season.addMediaFiles(mediaFiles);
        return season;
    }

    @Override
    public MediaFile createMediaFile(String name,  MediaSeason season) {
        return createMediaFile(name, null, null, season);
    }

    @Override
    public MediaFile createMediaFile(String name, String originalName, String torrentHash, MediaSeason season) {
        MediaFile mediaFile = new MediaFile();
        mediaFile.setName(name);
        mediaFile.setOriginalTorrentName(originalName);
        mediaFile.setTorrentHash(torrentHash);
        mediaFile.setMediaSeason(season);
        return mediaFile;
    }

    @Override
    public void deleteAllMedia() {
        mediaFileRepository.deleteAll();
        mediaSeasonRepository.deleteAll();
        mediaRepository.deleteAll();
    }

    @Override
    public List<Codec> findAllAudioCodecs() {
        return codecRepository.findAllAudioCodecs();
    }

    @Override
    public List<Codec> findAllVideoCodecs() {
        return codecRepository.findAllVideoCodecs();
    }

    @Override
    public List<Dub> getSeasonDubs(Media media, int seasonNum) {
        return mediaRepository.findMediaSeasonWithDubs(media.getId(), seasonNum).stream().flatMap(season -> season.getDubs().stream())
                .distinct()
                .collect(Collectors.toList());
    }

    @Override
    public int getLastSeason(Media media) {
        return mediaRepository.findLastSeasonById(media.getId()).orElse(2);
    }
}
