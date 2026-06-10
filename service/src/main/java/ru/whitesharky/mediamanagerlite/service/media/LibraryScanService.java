package ru.whitesharky.mediamanagerlite.service.media;

import jakarta.transaction.Transactional;
import org.springframework.scheduling.annotation.Async;

import java.util.concurrent.CompletableFuture;

public interface LibraryScanService {
    @Async
    @Transactional
    CompletableFuture<String> scanAllMedia();

}
