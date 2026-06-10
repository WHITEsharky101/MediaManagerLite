package ru.whitesharky.mediamanagerlite.service.qbittorrent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.whitesharky.mediamanagerlite.adapter.api.QBitAPI;
import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.domain.torrent.*;
import ru.whitesharky.mediamanagerlite.service.media.MediaNamingService;
import ru.whitesharky.mediamanagerlite.service.media.MediaService;
import ru.whitesharky.mediamanagerlite.service.settings.SettingsService;

import java.io.*;
import java.net.http.HttpResponse;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;


@Service
@Slf4j
@RequiredArgsConstructor
public class QBitServiceImpl implements QBitService {

    private final SettingsService settingsService;
    private final MediaService mediaService;
    private final MediaNamingService mediaNamingService;
    private volatile QBitAPI qBitAPI;
    private final HashMap<String, CompletableFuture<List<Torrent>>> completedTorrents;
    private static final ObjectMapper MAPPER = new ObjectMapper();


    @Override
    public QBitAPI getApi() {
        if (qBitAPI == null) {
            return qBitAPI = new QBitAPI(settingsService.findCurrentSettings());
        }
        return qBitAPI;
    }

    @Override
    public void reloadAPI() {
        qBitAPI = new QBitAPI(settingsService.findCurrentSettings());
    }

    @Override
    public void addAndProcessTorrents(List<MediaDto> mediaList) throws Exception {
        final AtomicBoolean renameMapsExecuted = new AtomicBoolean(false);

        CompletableFuture<Void> addAllFuture = CompletableFuture.runAsync(() -> {
            try {
                addAllTorrents(mediaList);
            } catch (Throwable t) {
                throw new CompletionException(t);
            }
        }).whenComplete((v, ex) -> {
            if (renameMapsExecuted.compareAndSet(false, true)) {
                try {
                    makeRenameMaps(mediaList);
                } catch (Throwable t) {
                    log.error("makeRenameMaps failed", t);
                }
            }
            if (ex != null) {
                log.error("addAllTorrents threw an exception", ex);
            }
        });

        CompletableFuture<Void> processing = addAllFuture.thenCompose(v -> {
            Set<String> categories = mediaList.stream()
                    .map(m -> m.getCategory() != null ? m.getCategory().getName() : null)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            for (String newCategoryName : categories) {
                completedTorrents.computeIfAbsent(newCategoryName, categoryName -> {
                    CompletableFuture<List<Torrent>> future = getTorrentList(
                            Map.of("filter", "completed", "category", categoryName, "sort", "name")
                    );

                    future.whenComplete((res, ex) -> {
                        if (ex != null) {
                            log.error("Failed to fetch completed torrents for category {}", categoryName, ex);
                            completedTorrents.remove(categoryName, future);
                        }
                    });
                    return future;
                });
            }

            List<CompletableFuture<MediaDto>> chains = mediaList.stream()
                    .map(media -> buildProcessingChainForMedia(media)
                            .thenApply(ignored -> media)
                            .exceptionally(ex -> {
                                log.error("Processing failed for media '{}' S'{}'", media.getName(), media.getSeasons().getFirst(), ex);
                                return null;
                            })
                    )
                    .toList();

            CompletableFuture<Void> all = CompletableFuture.allOf(chains.toArray(new CompletableFuture[0]));

            return all.thenRun(() -> {
            });
        });

        try {
            processing.get();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new Exception("Thread interrupted while processing torrents", ie);
        } catch (ExecutionException ee) {
            Throwable cause = ee.getCause() != null ? ee.getCause() : ee;
            throw new Exception("Error while processing torrents", cause);
        }

        List<MediaDto> succeeded = mediaList.stream()
                .filter(m -> {
                    CompletableFuture<HttpResponse<String>> f = m.getFuture();
                    if (f == null) return false;
                    if (f.isCompletedExceptionally()) return false;
                    try {
                        HttpResponse<String> response = f.getNow(null);
                        return response != null
                                && response.statusCode() == 200
                                && !"Fails.".equals(response.body());
                    } catch (Exception e) {
                        return false;
                    }
                })
                .toList();
        if (succeeded.isEmpty()) log.error("Failed to add torrents: Nothing added");
        else succeeded.forEach(mediaService::saveMedia);
    }

    private CompletableFuture<Void> buildProcessingChainForMedia(MediaDto media) {
        CompletableFuture<HttpResponse<String>> future = media.getFuture();

        if (future == null) {
            log.warn("No future for media '{}', skipping async processing", media.getName());
            return CompletableFuture.completedFuture(null);
        }

        return future.thenCompose(response -> {
                    if (response == null) {
                        return CompletableFuture.<HttpResponse<String>>failedFuture(
                                new QBitAddTorrentException("No response for media " + media.getName()));
                    }
                    if (response.statusCode() == 200 || response.statusCode() == 202 && !"Fails.".equals(response.body())) {
                        log.info("Add torrent response status={} body={}", response.statusCode(), response.body());
                        return CompletableFuture.completedFuture(response);
                    } else {
                        log.error("Failed to add torrent status={} body={}", response.statusCode(), response.body());
                        return CompletableFuture.<HttpResponse<String>>failedFuture(
                                new QBitAddTorrentException("Failed to add torrent: status=" + response.statusCode() + " body=" + response.body())
                        );
                    }
                })
                .thenCompose(resp -> skipUnnecessaryFiles(media))
                .thenCompose(unused -> renameTorrentFiles(media))
                .thenCompose(unused -> continueDownload(media))
                .whenComplete((v, ex) -> {
                    if (ex != null) {
                        log.error("Processing failed for media {}", media.getName(), ex);
                    }
                });
    }


    @Override
    public CompletableFuture<Void> renameTorrentFiles(MediaDto media) {
        Map<String, String> renameMap = Optional.ofNullable(media.getFileRenameMap())
                .orElse(Collections.emptyMap());

        List<CompletableFuture<Void>> validationFutures = renameMap.entrySet().stream()
                .map(entry -> getApi().renameTorrentFile(media.getTorrentHash(), entry.getKey(), entry.getValue())
                                    .thenCompose(response -> {
                                        if (response.statusCode() == 200 && !"Fails.".equals(response.body())) {
                                            return CompletableFuture.<Void>completedFuture(null);
                                        } else log.info("Rename failed for file: '{}'. Code: '{}', body '{}'", entry.getKey(), response.statusCode(), response.body());

                                        String errorMsg = response.statusCode() != 200
                                                ? "HTTP error: " + response.statusCode() + ", body: " + response.body()
                                                : "Rename failed for file " + entry.getKey();
                                        return CompletableFuture.<Void>failedFuture(new QBitAddTorrentException(errorMsg));
                                    })
                )
                .toList();

        if (validationFutures.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.allOf(validationFutures.toArray(new CompletableFuture[0]));
    }


    @Override
    public List<MediaDto> addAllTorrents(List<MediaDto> mediaList) {
        return mediaList.stream()
                .map(this::addNewTorrentAndSetHash).toList();
    }

    private MediaDto addNewTorrentAndSetHash(MediaDto media) {
        CompletableFuture<HttpResponse<String>> completableFuture = addNewTorrent(media);
        Map<String, Object> dict = TorrentDecoder.loadDictionary(media.getTorrentPath());
        media.setTorrentHash(TorrentDecoder.getTorrentHash(dict));
        media.setFuture(completableFuture);
        return media;
    }

    private CompletableFuture<HttpResponse<String>> addNewTorrent(MediaDto media) {
        return getApi()
                .addTorrent(media.getTorrentPath(),
                        mediaNamingService.generateMediaString(media),
                        mediaNamingService.generateTorrentString(media),
                        media.getCategory().getName(), media.isHevc(), media.isHideFromScan());
    }

    @Override
    public CompletableFuture<Void> skipUnnecessaryFiles(MediaDto media) {
        Set<Integer> indexes = media.getDefaultContentList().stream()
                .filter(torrentContentFile -> torrentContentFile.getPriority().equals(FilePriority.SKIP))
                .map(TorrentContentFile::getIndex)
                .collect(Collectors.toSet());

        if (indexes.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        return getApi()
                .setFilePriority(media.getTorrentHash(), indexes, FilePriority.SKIP.getPriorityIndex())
                .thenCompose(response -> {
                    log.info("Set file priority. Status: {} Body: {}", response.statusCode(), response.body());

                    if (response.statusCode() != 200) {
                        return CompletableFuture.<Void>failedFuture(
                                new QBitAddTorrentException(indexes.toString(), response.statusCode())
                        );
                    }

                    if ("Fails.".equals(response.body())) {
                        return CompletableFuture.failedFuture(
                                new QBitAddTorrentException("Failed to skip unnecessary files")
                        );
                    }

                    return CompletableFuture.completedFuture(null);
                });
    }

    @Override
    public List<TorrentContentFile> getTorrentContent(String hash) {
        TreeSet<TorrentContentFile> torrentContents = new TreeSet<>(Comparator.comparing(TorrentContentFile::getName));
        HttpResponse<String> response = getApi().getTorrentContent(hash);
        log.info("Torrent content. Status: {} Body: {}", response.statusCode(), response.body());
        JsonNode actualObj;
        try {
            actualObj = MAPPER.readTree(response.body());
        } catch (JsonProcessingException ex) {
            log.error("JSON reading error", ex);
            throw new RuntimeException(ex);
        }
        for (JsonNode oneObj : actualObj) {
            TorrentContentFile torrentContentFile = new TorrentContentFile();
            torrentContentFile.setIndex(oneObj.get("index").asInt());
            torrentContentFile.setName(oneObj.get("name").asText());
            torrentContentFile.setPriority(FilePriority.extractFilePriority(oneObj.get("priority").asInt()));
            torrentContentFile.setProgress((float) oneObj.get("progress").asDouble());
            torrentContents.add(torrentContentFile);
        }
        return new ArrayList<>(torrentContents);
    }

    @Override
    public List<MediaDto> makeRenameMaps(List<MediaDto> mediaList) {
        for (MediaDto media : mediaList) {
            Map<String, Object> dict = TorrentDecoder.loadDictionary(media.getTorrentPath());
            TreeSet<TorrentContentFile> fileNames = TorrentDecoder.getFileList(dict);
            media.setDefaultContentList(new ArrayList<>(fileNames));
            media.setFileRenameMap(mediaNamingService.generateRenameMap(media, media.getDefaultContentList()));
        }
        return mediaList;
    }

    @Override
    public CompletableFuture<Void> continueDownload(MediaDto media) {
        String torrentHash = media.getTorrentHash();
        String categoryName = media.getCategory().getName();
        String targetName = mediaNamingService.generateTorrentString(media);

        return getApi().recheckTorrent(torrentHash)
                .thenAccept(resp -> log.info("Recheck status: {} body: {}", resp.statusCode(), resp.body()))
                .thenCompose(v -> getApi().resume(torrentHash)
                        .thenAccept(resp -> {
                            log.info("Resume status: {} body: {}", resp.statusCode(), resp.body());
                        })
                )
                .thenCompose(v -> {
                    CompletableFuture<List<Torrent>> listFuture =
                            completedTorrents.getOrDefault(categoryName, CompletableFuture.completedFuture(Collections.emptyList()));

                    return listFuture.thenCompose(torrents -> {
                        if (torrents == null || torrents.isEmpty()) {
                            return CompletableFuture.completedFuture(null);
                        }

                        for (Torrent t : torrents) {
                            if (t == null) continue;
                            if (!Objects.equals(t.getName(), targetName)) continue;

                            TorrentState state = t.getState();
                            if (state == TorrentState.CHECKING_RESUME_DATA
                                    || state == TorrentState.DOWNLOADING
                                    || state == TorrentState.CHECKING_DL) {
                                return CompletableFuture.completedFuture(null);
                            }

                            return getApi().delete(t.getHash(), false)
                                    .thenAccept(resp -> log.info("Delete status: {} body: {}", resp.statusCode(), resp.body()));
                        }
                        return CompletableFuture.completedFuture(null);
                    });
                });
    }

    @Override
    public CompletableFuture<List<Torrent>> getTorrentList() {
        return getTorrentList(new HashMap<>());
    }

    @Override
    public CompletableFuture<List<Torrent>> getTorrentList(Map<String, String> parameters) {
        return getApi().getTorrentList(parameters)
                .thenApply(response -> {
                    log.info("Torrent list. Status: {} Body: {}", response.statusCode(), response.body());
                    if (response.statusCode() != 200 || "Fails.".equals(response.body())) {
                        throw new CompletionException(new QBitAddTorrentException(
                                "Failed to get torrent list: status=" + response.statusCode() + " body=" + response.body()
                        ));
                    }
                    return splitInfoByTorrent(response.body());
                });
    }

    private ArrayList<Torrent> splitInfoByTorrent(String allTorrentInfo) {
        ObjectMapper mapper = new ObjectMapper();
        ArrayList<Torrent> torrentList = new ArrayList<>();
        JsonNode actualObj;
        try {
            actualObj = mapper.readTree(allTorrentInfo);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
        for (JsonNode oneObj : actualObj) {
            torrentList.add(new Torrent(
                    oneObj.get("name").asText(),
                    oneObj.get("content_path").asText(),
                    oneObj.get("hash").asText(),
                    oneObj.get("category").asText(),
                    oneObj.get("added_on").asInt(),
                    TorrentState.fromValue(oneObj.get("state").asText()))
            );
        }
        return torrentList;
    }
}
