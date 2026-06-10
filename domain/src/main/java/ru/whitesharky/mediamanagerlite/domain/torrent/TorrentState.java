package ru.whitesharky.mediamanagerlite.domain.torrent;

public enum TorrentState {
    ERROR ("error"),
    MISSING_FILES ("missingFiles"),
    UPLOADING ("uploading"),
    PAUSED_UP ("pausedUP"),
    QUEUED_UP ("queuedUP"),
    STALLED_UP ("stalledUP"),
    CHECKING_UP ("checkingUP"),
    FORCED_UP ("forcedUP"),
    ALLOCATING ("allocating"),
    DOWNLOADING ("downloading"),
    META_DL ("metaDL"),
    PAUSED_DL ("pausedDL"),
    QUEUED_DL ("queuedDL"),
    STALLED_DL ("stalledDL"),
    CHECKING_DL ("checkingDL"),
    FORCED_DL ("forcedDL"),
    CHECKING_RESUME_DATA ("checkingResumeData"),
    MOVING ("moving"),
    UNKNOWN ("unknown");

    private String state;

    TorrentState(String state) {
        this.state = state;
    }

    public static TorrentState fromValue(String value) {
        for (TorrentState state : values()) {
            if (state.state.equalsIgnoreCase(value)) {
                return state;
            }
        }
        return UNKNOWN;
    }

    public String getState() {
        return state;
    }
}
