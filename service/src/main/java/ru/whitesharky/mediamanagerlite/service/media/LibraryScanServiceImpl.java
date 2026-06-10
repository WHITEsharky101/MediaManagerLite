package ru.whitesharky.mediamanagerlite.service.media;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bramp.ffmpeg.probe.FFmpegProbeResult;
import net.bramp.ffmpeg.probe.FFmpegStream;
import net.bramp.ffmpeg.shared.CodecType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.whitesharky.mediamanagerlite.domain.FFmpegControl;
import ru.whitesharky.mediamanagerlite.domain.UserSettings;
import ru.whitesharky.mediamanagerlite.domain.codec.Codec;
import ru.whitesharky.mediamanagerlite.domain.media.*;
import ru.whitesharky.mediamanagerlite.domain.torrent.Torrent;
import ru.whitesharky.mediamanagerlite.domain.torrent.TorrentContentFile;
import ru.whitesharky.mediamanagerlite.service.qbittorrent.QBitService;
import ru.whitesharky.mediamanagerlite.service.settings.SettingsService;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Slf4j
@RequiredArgsConstructor
public class LibraryScanServiceImpl implements LibraryScanService {
    private final SettingsService settingsService;
    private final MediaService mediaService;
    private final MediaNamingService mediaNamingService;
    private final QBitService qBitService;
    private static final Pattern SEASON_PATTERN = Pattern.compile("(?i)(.+?) S(\\d+) \\[(.+?)]");
    private static final PathMatcher VIDEO_MATCHER = FileSystems.getDefault().getPathMatcher("glob:*.{mkv,mp4,avi}");

    /**
     * Per-scan context holding all mutable state that was previously stored as instance fields.
     * This prevents race conditions when multiple scans run concurrently on the singleton bean.
     */
    private static class ScanContext {
        final Map<String, Dub> dubCache = new ConcurrentHashMap<>();
        final Map<String, Codec> videoCodecCache = new ConcurrentHashMap<>();
        final Map<String, Codec> audioCodecCache = new ConcurrentHashMap<>();
        CompletableFuture<List<Torrent>> torrents;
        FFmpegControl fFmpegControl;
        Path libPath;

        private final SettingsService settingsService;
        private final MediaService mediaService;

        ScanContext(SettingsService settingsSvc, MediaService mediaSvc) {
            this.settingsService = settingsSvc;
            this.mediaService = mediaSvc;
            // Pre-populate caches at construction time
            settingsSvc.findAllDubs()
                    .forEach(dub -> dubCache.put(dub.getName(), dub));
            mediaSvc.findAllVideoCodecs()
                    .forEach(codec -> videoCodecCache.put(codec.getName(), codec));
            mediaSvc.findAllAudioCodecs()
                    .forEach(codec -> audioCodecCache.put(codec.getName(), codec));
        }

        Dub resolveDub(String name) {
            return dubCache.computeIfAbsent(name, n -> settingsService.findOrCreateDubByName(n));
        }

        Codec resolveCodec(String name, CodecType codecType) {
            Map<String, Codec> cache = codecType == CodecType.VIDEO ? videoCodecCache : audioCodecCache;
            return cache.computeIfAbsent(name, n -> mediaService.findOrCreateCodecByNameAndType(n, codecType));
        }
    }

    @Override
    @Async
    @Transactional
    public CompletableFuture<String> scanAllMedia() {
        ScanContext context = new ScanContext(settingsService, mediaService);

        UserSettings settings = settingsService.findCurrentSettings();
        context.libPath = settings.getLibPath().stream()
                .findFirst().map(Path::of)
                .orElseThrow(() -> new IllegalStateException("Library path undefined"));

        if (!Files.isDirectory(context.libPath)) {
            log.warn("Library path invalid: {}", context.libPath);
            return CompletableFuture.completedFuture("Invalid library path");
        }

        context.fFmpegControl = new FFmpegControl(settingsService.findCurrentSettings().getFfmpegPath());

        settingsService.getCategories().stream()
                .filter(category -> category.getCategoryType().equals(CategoryType.SERIES))
                .forEach(category -> scanCategory(context, context.libPath.resolve(category.getName()),
                        category));

        return CompletableFuture.completedFuture("Scan completed successfully");
    }

    private void scanCategory(ScanContext context, Path categoryPath, Category category) {
        if (!Files.isDirectory(categoryPath)) {
            log.warn("Category path does not exist: {}", categoryPath);
            return;
        }

        context.torrents = qBitService.getTorrentList(
                Map.of("category", category.getName(),
                        "filter", "completed",
                        "sort", "save_path"));

        try (Stream<Path> stream = Files.list(categoryPath)) {
            stream
                    .filter(Files::isDirectory)
                    .forEach(mediaDir -> processMediaFolder(context, mediaDir, category));
            log.info("Scan complete for {}", category.getName());
        } catch (IOException e) {
            log.error("Failed to list media in {}", category.getName(), e);
        }
    }

    private void processMediaFolder(ScanContext context, Path mediaDir, Category category) {
        String mediaName = mediaDir.getFileName().toString();
        Media media = mediaService.findOrCreateMedia(mediaName, mediaNamingService.makeCleanName(mediaName), category);
        if (!media.getSeasons().isEmpty() && Objects.equals(media.getLastModified(), getLastModificationTime(mediaDir))) {
            scanSeasonsFromDB(context, media.getSeasons(), mediaDir);
        } else syncSeasonsWithDB(context, media, mediaDir);
        if (media.getImage() == null) {
            media.setImageData(getPosterImageData(mediaDir));
        }
        media.setLastModified(getLastModificationTime(mediaDir));
        mediaService.saveMedia(media);
        log.info("Saved {}, with {} seasons.",media.getName(), media.getSeasons().size());
    }

    //Get seasons from the folder,
    //then compare them with those in the database.
    private void syncSeasonsWithDB(ScanContext context, Media media, Path mediaPath) {
        if (media.getSeasons().isEmpty()) {
            Set<MediaSeason> seasons = scanSeasonsFromDir(context, mediaPath, media, true);
            media.addMediaSeasons(seasons);
            return;
        }
        Set<MediaSeason> scanFiles = scanSeasonsFromDir(context, mediaPath, media, false);
        Set<MediaSeason> dbFiles = media.getSeasons();

        for (MediaSeason scan : scanFiles) {
            if (dbFiles.contains(scan)) {
                MediaSeason db = dbFiles.stream()
                        .filter(scan::equals)
                        .findFirst()
                        .orElseThrow();
                if (!Objects.equals(db.getLastModified(), scan.getLastModified())) {
                    syncFilesWithDB(context, scan, mediaPath.resolve(mediaNamingService.generateSeasonFolderString(scan)));
                } else scanFilesFromDB(context, scan.getMediaFiles(), mediaPath.resolve(mediaNamingService.generateSeasonFolderString(scan)));
            } else {
                dbFiles.add(scan);
                scanFilesFromDir(context, scan, mediaPath.resolve(mediaNamingService.generateSeasonFolderString(scan)), true);
            }
        }

        dbFiles.retainAll(scanFiles);
    }

    private Set<MediaSeason> scanSeasonsFromDir(ScanContext context, Path dir, Media media, boolean fullScan) {
        try (Stream<Path> stream = Files.list(dir).filter(Files::isDirectory)) {
            Stream<MediaSeason> seasonsStream = stream
                    .map(path -> createSeason(context, path, media))
                    .flatMap(Optional::stream);

            if (fullScan) {
                seasonsStream = seasonsStream.peek(
                        season -> {
                            Set<MediaFile> files = scanFilesFromDir(context, season, dir.resolve(mediaNamingService.generateSeasonFolderString(season)), true);
                            season.addMediaFiles(files);
                        }
                );
            }

            return seasonsStream.collect(Collectors.toSet());
        } catch (IOException e) {
            log.error("Error listing video files in {}", dir, e);
            return Set.of();
        }
    }

    private Optional<MediaSeason> createSeason(ScanContext context, Path seasonPath, Media media) {
        String name = seasonPath.getFileName().toString();
        Matcher matcher = SEASON_PATTERN.matcher(name);
        if (matcher.matches()) {
            int seasonNum = Integer.parseInt(matcher.group(2));
            List<Dub> dubs = Arrays.stream(matcher.group(3).split("\\s*,\\s*"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(context::resolveDub)
                    .toList();
            boolean hidden = Files.isDirectory(seasonPath.resolve(".tmp"));
            MediaSeason season = new MediaSeason(seasonNum, dubs, hidden);
            season.setLastModified(getLastModificationTime(seasonPath));
            season.setHideFromScan(hidden);
            season.setMedia(media);
            return Optional.of(season);
        }
        log.debug("Skipping non-season folder: {}", seasonPath);
        return Optional.empty();

    }

    //The path to the season is taken from the database
    //If the season folder has not been modified, scan files from the database
    //If it has been modified, compare files with the database.
    private void scanSeasonsFromDB(ScanContext context, Set<MediaSeason> seasons, Path mediaDir) {
        seasons.forEach(season -> {
            Path seasonPath = mediaDir
                    .resolve(mediaNamingService.generateSeasonFolderString(season));
            Instant newTime = getLastModificationTime(seasonPath);
            if (!season.getMediaFiles().isEmpty()
                    && Objects.equals(season.getLastModified(), newTime)) {
                scanFilesFromDB(context, season.getMediaFiles(), seasonPath);
            } else {
                season.setLastModified(newTime);
                syncFilesWithDB(context, season, seasonPath);
            }
        });
    }

    //The file path is taken from the database
    //If the file has been changed, update it
    private void scanFilesFromDB(ScanContext context, Set<MediaFile> mediaFiles, Path seasonPath) {
        mediaFiles.forEach(file -> {
            Path filePath = seasonPath
                    .resolve(file.getName());
            if (!Objects.equals(file.getLastModified(), getLastModificationTime(filePath))) {
                modifyFileData(context, file, filePath, false);
            }
        });
    }

    //Get files from the folder,
    //then compare them with those in the database.
    private void syncFilesWithDB(ScanContext context, MediaSeason season, Path seasonPath) {
        if (season.getMediaFiles().isEmpty()) {
            Set<MediaFile> files = scanFilesFromDir(context, season, seasonPath, true);
            season.addMediaFiles(files);
            return;
        }
        Set<MediaFile> scanFiles = scanFilesFromDir(context, season, seasonPath, false);
        Set<MediaFile> dbFiles = season.getMediaFiles();

        for (MediaFile scan : scanFiles) {
            if (dbFiles.contains(scan)) {
                MediaFile db = dbFiles.stream()
                        .filter(scan::equals)
                        .findFirst()
                        .orElseThrow();
                if (!Objects.equals(db.getLastModified(), scan.getLastModified())) {
                    modifyFileData(context, db, seasonPath.resolve(db.getName()), true);
                    db.setLastModified(scan.getLastModified());
                }
            } else {
                modifyFileData(context, scan, seasonPath.resolve(scan.getName()), true);
                dbFiles.add(scan);
            }
        }
        dbFiles.retainAll(scanFiles);
    }

    private Set<MediaFile> scanFilesFromDir(ScanContext context, MediaSeason season, Path dir, boolean fullScan) {
        try (Stream<Path> stream = Files.list(dir)) {
            return stream
                    .parallel()
                    .filter(this::isEpisodeFile)
                    .map(path -> createMediaFile(context, path, season, fullScan))
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            log.error("Error listing video files in {}", dir, e);
            return Set.of();
        }
    }

    private boolean isEpisodeFile(Path file) {
        if (VIDEO_MATCHER.matches(file.getFileName())) {
            return true;
        } else {
            log.debug("Skipping unrecognized file: {}", file);
            return false;
        }
    }

    private MediaFile createMediaFile(ScanContext context, Path file, MediaSeason season, boolean fullScan) {
        MediaFile mf = mediaService.createMediaFile(file.getFileName().toString(), season);
        mf.setLastModified(getLastModificationTime(file));
        if (fullScan) modifyFileData(context, mf, file, true);
        return mf;
    }

    private void modifyFileData(ScanContext context, MediaFile mediaFile, Path filePath, boolean fullScan) {
        if (fullScan || mediaFile.getFileSize() == 0) {
            mediaFile.setFileSize(filePath.toFile().length());
        }

        if (fullScan || mediaFile.getAudioStreams().isEmpty() || mediaFile.getVideoCodec() == null) {
            FFmpegProbeResult probeResult = context.fFmpegControl.getProbeResult(filePath.toString());
            if (probeResult != null) {
                processStreams(context, probeResult, mediaFile);
            }
            //ToDo This is probably not needed
            context.fFmpegControl.release();
        }

        if (fullScan || mediaFile.getTorrentHash() == null)  {
            compareTorrent(filePath, mediaFile, context.torrents);
        }
    }

    private void compareTorrent(Path seasonDir, MediaFile mediaFile, CompletableFuture<List<Torrent>> futureTorrents) {
        try {
            List<Torrent> torrents = futureTorrents.get(10, TimeUnit.SECONDS);
            if (torrents == null || torrents.isEmpty()) {
                return;
            }

            for (Torrent torrent : torrents) {
                if (torrent.getPath().equals(seasonDir.toString())) {
                    mediaFile.setTorrentHash(torrent.getHash());
                    return;
                } else if (torrent.getPath().equals(seasonDir.getParent().toString())) {
                    mediaFile.setTorrentHash(torrent.getHash());
                    return;
                }
            }

            for (Torrent torrent : torrents) {
                if (torrent.getPath().equals(seasonDir.getParent().toString())) {
                    List<TorrentContentFile> torrentContent = qBitService.getTorrentContent(torrent.getHash());
                    var file = new TorrentContentFile();
                    file.setName(seasonDir.getFileName().toString());
                    if (torrentContent.contains(file)) {
                        mediaFile.setTorrentHash(torrent.getHash());
                        return;
                    }
                }
            }
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            log.warn("Failed to resolve torrent hash for {}: {}", seasonDir, e.getMessage());
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private Instant getLastModificationTime(Path path) {
        try {
            return Files.getLastModifiedTime(path).toInstant().truncatedTo(ChronoUnit.MICROS);
        } catch (IOException e) {
            log.warn("Can't get last modified time for: {}", path, e);
            return null;
        }
    }

    private byte[] getPosterImageData(Path mediaPath) {
        try {
            return Files.walk(mediaPath, 1)
                    .filter(this::isPosterFile)
                    .findFirst()
                    .map(this::resizeImage)
                    .orElse(null);
        } catch (IOException e) {
            log.warn("No poster found for {}: {}", mediaPath, e.getMessage());
            return null;
        }
    }

    private boolean isPosterFile(Path path) {
        if (Files.isDirectory(path)) return false;

        String fileName = path.getFileName().toString().toLowerCase();
        return fileName.startsWith("poster.")&&
                (fileName.endsWith(".jpg") ||
                        fileName.endsWith(".jpeg") ||
                        fileName.endsWith(".png"));
    }

    private byte[] resizeImage(Path imagePath) {
        BufferedImage originalImage = null;
        try {
            originalImage = ImageIO.read(imagePath.toFile());
        } catch (IOException ex) {
            log.error("Error reading image: {}", imagePath, ex);
            throw new UncheckedIOException("Error reading image: " + imagePath, ex);
        }
        if (originalImage == null) {
            return null;
        }

        int targetWidth = 180;
        int targetHeight = 270;

        double widthRatio = (double) targetWidth / originalImage.getWidth();
        double heightRatio = (double) targetHeight / originalImage.getHeight();
        double scaleRatio = Math.min(widthRatio, heightRatio);

        int scaledWidth = (int) (originalImage.getWidth() * scaleRatio);
        int scaledHeight = (int) (originalImage.getHeight() * scaleRatio);

        BufferedImage scaledImage = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = scaledImage.createGraphics();

        int x = (targetWidth - scaledWidth) / 2;
        int y = (targetHeight - scaledHeight) / 2;

        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.drawImage(originalImage, x, y, scaledWidth, scaledHeight, null);
        g2d.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ImageIO.write(scaledImage, "jpg", baos);
        } catch (IOException ex) {
            log.error("Error scaling image: {}", imagePath, ex);
            throw new UncheckedIOException("Error scaling image: " + imagePath, ex);
        }
        return baos.toByteArray();
    }

    private void processStreams(ScanContext context, FFmpegProbeResult probeResult, MediaFile mediaFile) {
        if (probeResult != null) {
            Set<AudioStreams> audioStreams = new HashSet<>();
            Codec videoCodec = null;

            for (FFmpegStream stream : probeResult.getStreams()) {
                if (stream.codec_type == CodecType.AUDIO) {
                    AudioStreams audio = getFileAudio(context, stream);
                    audio.setMediaFile(mediaFile);
                    audioStreams.add(audio);
                } else if (stream.codec_type == CodecType.VIDEO) {
                    videoCodec = context.resolveCodec(stream.codec_name, stream.codec_type);
                }
            }

            mediaFile.setVideoCodec(videoCodec);
            mediaFile.addAudioStreams(audioStreams);
        }
    }

    private AudioStreams getFileAudio(ScanContext context, FFmpegStream stream) {
        AudioStreams audioStreams = new AudioStreams();
        if (stream.tags!=null) {
            audioStreams.setStreamIndex(stream.index);
            audioStreams.setStreamName(stream.tags.get("title"));
            audioStreams.setStreamLanguage(stream.tags.get("language"));
        }
        audioStreams.setAudioChannels(stream.channels);
        Codec codec = context.resolveCodec(stream.codec_name, stream.codec_type);
        audioStreams.setCodec(codec);
        return audioStreams;
    }
}
