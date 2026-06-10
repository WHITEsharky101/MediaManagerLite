package ru.whitesharky.mediamanagerlite.service.qbittorrent;

public class QBitAddTorrentException extends Exception{
    public QBitAddTorrentException(String message, int status) {
        super(message + " status code: " + status);
    }

    public QBitAddTorrentException(String message) {
        super(message);
    }
}
