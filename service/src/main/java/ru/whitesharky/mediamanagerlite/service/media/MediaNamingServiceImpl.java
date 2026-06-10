package ru.whitesharky.mediamanagerlite.service.media;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.CategoryType;
import ru.whitesharky.mediamanagerlite.domain.media.Dub;
import ru.whitesharky.mediamanagerlite.domain.media.MediaSeason;
import ru.whitesharky.mediamanagerlite.domain.torrent.FilePriority;
import ru.whitesharky.mediamanagerlite.domain.torrent.TorrentContentFile;

import java.io.File;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Slf4j
public class MediaNamingServiceImpl implements MediaNamingService{
    private static final String SEPARATOR = File.separator;
    private static final Set<String> VIDEO_EXTS = Set.of("mkv", "mp4", "avi", "wmv", "mov", "ts", "webm", "vob");
    private static final Set<String> AUDIO_EXTS = Set.of("mka", "flac", "mp3", "aac", "ac3", "dts", "m4a", "wma", "ogg");
    private static final Set<String> SUB_EXTS = Set.of("ass", "srt");

    private static final Pattern SPECIAL_DIR_PATTERN = Pattern.compile("(?i)(sp(ecial)?s?|ovas?)");
    private static final Pattern SPECIAL_FILENAME_PATTERN = Pattern.compile("(?i)(?:^|[-._ (\\[])((?:sp(?:ecial)?|ova)\\d*|s0+e\\d+|\\d+\\.5)(?=[-._ \\])]|$)");
    private static final Pattern SPECIAL_NUMBER_PATTERN = Pattern.compile("(?i)(?:^|[-._ (\\[])(?:sp(?:ecial)?|ova|s0+e0*)[-._: ]*0*(\\d+)");
    private static final String TMP_SUFFIX = SEPARATOR + ".tmp";

    @Override
    public Map<String, String> generateRenameMap(MediaDto dto, List<TorrentContentFile> contentFiles) {
        Map<String, String> renameMap = new HashMap<>();
        Path lastRootDir = null;
        dto.setPreviousSpecialsCount(dto.getPreviousSeriesCount());

        IndexHolder videoIndex = new IndexHolder(dto.getPreviousSeriesCount(), dto.getPreviousSpecialsCount());
        IndexHolder audioIndex = new IndexHolder(dto.getPreviousSeriesCount(), dto.getPreviousSpecialsCount());
        IndexHolder subtitleIndex = new IndexHolder(dto.getPreviousSeriesCount(), dto.getPreviousSpecialsCount());

        List<TorrentContentFile> filteredFiles = contentFiles.stream()
                .filter(file -> file.getPriority().equals(FilePriority.NORMAL))
                .toList();

        for (TorrentContentFile file : filteredFiles) {
            if (!file.getPriority().equals(FilePriority.NORMAL)) continue;

            Path filePath = Path.of(file.getName());
            Path parentDir = filePath.getParent();

            if (!Objects.equals(parentDir, lastRootDir)) {
                lastRootDir = parentDir;
                videoIndex.reset(dto.getPreviousSeriesCount(), dto.getPreviousSpecialsCount());
                audioIndex.reset(dto.getPreviousSeriesCount(), dto.getPreviousSpecialsCount());
                subtitleIndex.reset(dto.getPreviousSeriesCount(), dto.getPreviousSpecialsCount());
            }

            String newPath = determineNewFilePath(filePath, dto, videoIndex, audioIndex, subtitleIndex);
            if (newPath != null) {
                renameMap.put(filePath.toString(), newPath);
            }
        }

        return renameMap;
    }

    private String determineNewFilePath(Path filePath, MediaDto dto,
                                        IndexHolder videoIndex, IndexHolder audioIndex,
                                        IndexHolder subtitleIndex) {

        String ext = getExtension(filePath);
        if (ext == null) return null;

        if (VIDEO_EXTS.contains(ext)) {
            return generateNewFileName(filePath, dto, videoIndex, ext);
        } else if (AUDIO_EXTS.contains(ext)) {
            return generateNewFileName(filePath, dto, audioIndex, ext);
        } else if (SUB_EXTS.contains(ext)) {
            return generateNewFileName(filePath, dto, subtitleIndex, ext);
        }
        return null;
    }

    private String getExtension(Path path) {
        String name = path.getFileName().toString();
        int dotIndex = name.lastIndexOf(".");
        if (dotIndex >= 0) return name.substring(dotIndex + 1).toLowerCase();
        return null;
    }

    private String generateNewFileName(Path filePath, MediaDto dto, IndexHolder index, String ext) {
        boolean isSpecial = isFileSpecial(filePath);

        int currentIndex = isSpecial
                ? determineSpecialIndex(filePath, dto, index)
                : index.nextEpisode();

        String newName = generateMediaFileName(dto, currentIndex, isSpecial) + "." + ext;
        Path parentPath = filePath.getParent();
        return parentPath == null ? newName : parentPath.resolve(newName).toString();
    }

    private int determineSpecialIndex(Path filePath, MediaDto dto, IndexHolder index) {
        boolean isZeroSeason = dto.getSeasons().getFirst().getSeasonNum().equals(0);
        int specialNumber = isZeroSeason ? 0 : tryGetSpecialNumber(filePath);

        if (specialNumber > 0 && !index.isSpecialNumberUsed(specialNumber)) {
                index.markSpecialNumberUsed(specialNumber);
                return specialNumber;
        } else {
            return index.nextAvailableSpecial();
        }
    }

    private static class IndexHolder {
        int episodeIndex;
        int specialIndex;
        private final Set<Integer> usedSpecialNumbers = new HashSet<>();

        IndexHolder(int episodeIndex, int specialIndex) {
            this.episodeIndex = episodeIndex;
            this.specialIndex = specialIndex;
        }

        synchronized void reset(int episodeIndex, int specialIndex) {
            this.episodeIndex = episodeIndex;
            this.specialIndex = specialIndex;
            usedSpecialNumbers.clear();
        }

        synchronized int nextEpisode() {
            return ++episodeIndex;
        }

        synchronized void markSpecialNumberUsed(int number) {
            if (number > 0) usedSpecialNumbers.add(number);
        }

        synchronized boolean isSpecialNumberUsed(int number) {
            return usedSpecialNumbers.contains(number);
        }

        synchronized int nextAvailableSpecial() {
            do {
                specialIndex++;
            } while (usedSpecialNumbers.contains(specialIndex));
            markSpecialNumberUsed(specialIndex);
            return specialIndex;
        }
    }

    @Override
    public String generateMediaFileName(MediaDto dto, int index, boolean isSpecial) {
        if (dto.getCategory().getCategoryType().equals(CategoryType.SERIES)) {
            int seasonNum = isSpecial ? 0 : dto.getSeasons().getFirst().getSeasonNum();
            return String.format("%s S%02dE%02d%s",
                    dto.getName(),
                    seasonNum,
                    index,
                    generateHEVCString(dto.isHevc()));
        }
        return dto.getName();
    }

    private boolean isFileSpecial(Path filePath) {
        //ToDo Compare with name for presence of sp, special
        Path parent = filePath.getParent();
        return (parent != null && SPECIAL_DIR_PATTERN.matcher(parent.toString()).find()) ||
                SPECIAL_FILENAME_PATTERN.matcher(filePath.getFileName().toString()).find();
    }

    private int tryGetSpecialNumber(Path filePath) {
        Matcher matcher = SPECIAL_NUMBER_PATTERN.matcher(filePath.getFileName().toString());
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
    }

    @Override
    public String generateTorrentString(MediaDto dto) {
        return dto.getName() +
                generateSeasonString(dto, true, false) +
                generateDubsString(dto.getSeasons().getFirst().getDubs());
    }

    @Override
    public String generateBasePath(String libPath, String categoryName) {
        return String.format("%s%s%s%s",
                libPath,
                SEPARATOR,
                categoryName,
                SEPARATOR);
    }

    @Override
    public String generateMediaString(MediaDto dto) {
        String basePath = generateBasePath(dto.getPath(), dto.getCategory().getName());

        if (dto.getCategory().getCategoryType().equals(CategoryType.SERIES)) {
            basePath += dto.getName() + SEPARATOR;
        }

        return basePath +
                dto.getName() +
                generateSeasonString(dto, false, false) +
                generateDubsString(dto.getSeasons().getFirst().getDubs()) +
                generateScanHideString(dto.isHideFromScan());
    }

    private String generateDubsString(List<Dub> dubs) {
        if (dubs == null || dubs.isEmpty()) return "";
        return " [" + dubs.stream().map(Dub::getName).collect(Collectors.joining(", ")) + "]";
    }

    private String generateSeasonString(MediaDto dto, boolean includePrevEpisodes, boolean isSpecial) {
        if (!dto.getCategory().getCategoryType().equals(CategoryType.SERIES)) return "";

        int seasonNum = isSpecial ? 0 : dto.getSeasons().getFirst().getSeasonNum();
        if (includePrevEpisodes && dto.getPreviousSeriesCount() > 0) {
            return String.format(" S%02d.%d", seasonNum, dto.getPreviousSeriesCount() + 1);
        }
        return String.format(" S%02d", seasonNum);
    }

    @Override
    public String generateSeasonFolderString(MediaSeason season) {
        return String.format("%s S%02d%s",
                season.getMedia().getName(),
                season.getSeasonNum(),
                generateDubsString(season.getDubs()));
    }

    private String generateScanHideString(boolean hideFromScan) {
        return hideFromScan ? TMP_SUFFIX : "";
    }

    private String generateHEVCString(boolean HEVC) {
        return HEVC ? " [HEVC]" : "";
    }

    @Override
    public String makeCleanName(String name) {
        return name.replaceAll("[^a-zA-Z0-9А-Яа-яЁё]", "").toLowerCase();
    }
}
