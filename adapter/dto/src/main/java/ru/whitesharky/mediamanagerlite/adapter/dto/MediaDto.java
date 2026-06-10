package ru.whitesharky.mediamanagerlite.adapter.dto;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.util.Pair;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.Media;
import ru.whitesharky.mediamanagerlite.domain.media.MediaSeason;
import ru.whitesharky.mediamanagerlite.domain.torrent.TorrentContentFile;

import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@Getter
@Setter
public class MediaDto {
    private String name = "";
    private String cleanName = "";
    private Category category;
    private Path torrentPath;
    private String dubs;
    private boolean hideFromScan = false;
    private boolean hevc = false;
    private String path = "";
    private String torrentHash;
    private byte[] imageData;
    private Integer previousSeriesCount = 0;
    private Integer previousSpecialsCount = 0;
    private List<TorrentContentFile> defaultContentList;
    private Map<String, String> fileRenameMap;
    private List<MediaSeason> seasons = new ArrayList<>();

    private CompletableFuture<HttpResponse<String>> future;
    private Pair<Integer, Integer> videoIndex;
    private Pair<Integer, Integer> audioIndex;
    private Pair<Integer, Integer> subtitleIndex;

    public void addSeason(MediaSeason season) {
        seasons.add(season);
    }

    public static MediaDto from(Media media) {
        var dto = new MediaDto();
        dto.setName(media.getName());
        dto.setCleanName(media.getCleanName());
        dto.setCategory(media.getCategory());
        dto.setSeasons(media.getSeasons().stream().toList());
        return dto;
    }
}
