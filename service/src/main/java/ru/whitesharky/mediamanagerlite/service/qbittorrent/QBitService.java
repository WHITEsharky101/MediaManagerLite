package ru.whitesharky.mediamanagerlite.service.qbittorrent;

import ru.whitesharky.mediamanagerlite.adapter.api.QBitAPI;
import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.domain.torrent.Torrent;
import ru.whitesharky.mediamanagerlite.domain.torrent.TorrentContentFile;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public interface QBitService {

    void addAndProcessTorrents(List<MediaDto> mediaList) throws Exception;

    List<MediaDto> addAllTorrents(List<MediaDto> mediaList);
    CompletableFuture<List<Torrent>> getTorrentList();
    CompletableFuture<List<Torrent>> getTorrentList(Map<String, String> parameters);
    CompletableFuture<Void> skipUnnecessaryFiles(MediaDto media);
    List<MediaDto> makeRenameMaps(List<MediaDto> mediaList);
    List<TorrentContentFile> getTorrentContent(String hash);

//    List<MediaDto> setDefaultContentList(List<MediaDto> mediaList);

    CompletableFuture<Void> renameTorrentFiles(MediaDto media);
    CompletableFuture<Void> continueDownload(MediaDto media);

    QBitAPI getApi();

    void reloadAPI();
}
