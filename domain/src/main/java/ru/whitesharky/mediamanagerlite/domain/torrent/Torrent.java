package ru.whitesharky.mediamanagerlite.domain.torrent;

import lombok.Getter;
import lombok.Setter;
import ru.whitesharky.mediamanagerlite.domain.media.MediaFile;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;

@Getter
@Setter
public class Torrent {
    private String name;
    private String path;
    private String category;
    private final String hash;
    private final int addDate;
    private Set<TorrentContentFile> torrentFiles;
    private TorrentState state;

    public Torrent(String name, String path, String hash, String category, int date, TorrentState state) {
        this.name = name;
        this.path = path;
        this.hash = hash;
        this.category = category;
        this.addDate = date;
        this.state = state;
    }

    @Override
    public int hashCode() {
        return Objects.hash(hash);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || obj.getClass() != this.getClass()) {
            return false;
        }
        Torrent compTorrent = (Torrent) obj;
        return Objects.equals(hash, compTorrent.hash);
    }
}