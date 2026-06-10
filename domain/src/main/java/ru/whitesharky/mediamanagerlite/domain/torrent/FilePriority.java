package ru.whitesharky.mediamanagerlite.domain.torrent;

public enum FilePriority {
    //0	Do not download
    //1	Normal priority
    //6	High priority
    //7	Maximal priority
    SKIP (0),
    NORMAL (1),
    HIGH (6),
    MAXIMUM (7);

    private int priorityIndex;

    FilePriority(int priorityIndex) {
        this.priorityIndex = priorityIndex;
    }

    public static FilePriority extractFilePriority(int priority) {
        return switch (priority) {
            case 0 -> FilePriority.SKIP;
            case 1 -> FilePriority.NORMAL;
            case 6 -> FilePriority.HIGH;
            case 7 -> FilePriority.MAXIMUM;
            //Прописать ошибку
            default -> throw new RuntimeException();
        };
    }

    public int getPriorityIndex() {
        return priorityIndex;
    }

    public void setPriorityIndex(int priorityIndex) {
        this.priorityIndex = priorityIndex;
    }
}
