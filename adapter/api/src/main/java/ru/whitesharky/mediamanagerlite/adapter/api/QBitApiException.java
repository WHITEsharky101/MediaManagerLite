package ru.whitesharky.mediamanagerlite.adapter.api;

class QBitApiException extends RuntimeException {

    public QBitApiException(int statusCode, String message) {
        super(message + " (status code " + statusCode + ")");
    }

    public QBitApiException(int statusCode, String message, Throwable cause) {
        super(message + " (status code " + statusCode + ")", cause);
    }

    public QBitApiException(int statusCode, String message, String body) {
        super(message + " (status code " + statusCode + "): " + body);
    }
}
