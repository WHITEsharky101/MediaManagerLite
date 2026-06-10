package ru.whitesharky.mediamanagerlite.domain.torrent;

import lombok.Getter;
import lombok.Setter;

import java.util.Objects;

@Setter
@Getter
public class TorrentContentFile {
    private int index;
    private String hash;
    private String name;
    private FilePriority priority;
    private float progress;

    @Override
    public int hashCode() {
        return Objects.hash(name);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || obj.getClass() != this.getClass()) {
            return false;
        }
        TorrentContentFile compFile = (TorrentContentFile) obj;
        return Objects.equals(name, compFile.name);
    }
}
