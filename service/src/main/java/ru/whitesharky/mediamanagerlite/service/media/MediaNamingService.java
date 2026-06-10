package ru.whitesharky.mediamanagerlite.service.media;

import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.MediaSeason;
import ru.whitesharky.mediamanagerlite.domain.torrent.TorrentContentFile;

import java.util.List;
import java.util.Map;

public interface MediaNamingService {
    Map<String, String> generateRenameMap(MediaDto dto, List<TorrentContentFile> contentFiles);

    String generateMediaFileName(MediaDto dto, int index, boolean isSpecial);

    String generateTorrentString(MediaDto dto);

    String generateBasePath(String libPath, String category);

    String generateMediaString(MediaDto dto);

    String generateSeasonFolderString(MediaSeason season);

    String makeCleanName(String name);
}
