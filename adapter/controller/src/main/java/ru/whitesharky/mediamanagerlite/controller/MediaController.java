package ru.whitesharky.mediamanagerlite.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import ru.whitesharky.mediamanagerlite.domain.media.Media;
import ru.whitesharky.mediamanagerlite.service.media.LibraryScanService;
import ru.whitesharky.mediamanagerlite.service.media.MediaService;

import java.util.*;

@Slf4j
@Controller
@RequiredArgsConstructor
public class MediaController {
    private final MediaService mediaService;
    private final LibraryScanService libraryScanService;


    @GetMapping("/")
    public String redirectHome(Model model) {
        return home(model);
    }

    @GetMapping("/home")
    public String home(Model model) {
        List<Media> mediaList = mediaService.findAllMedia();
        model.addAttribute("mediaList", mediaList);
        return "home";
    }

    @GetMapping("/test-main")
    public String testMain(Model model) {
        List<Media> mediaList = mediaService.findAllMedia();
        model.addAttribute("mediaList", mediaList);
        return "test-main";
    }

    @GetMapping("/scan")
    public String scanMedia(Model model) {
        libraryScanService.scanAllMedia().exceptionally(ex -> {
            log.error("Scan error", ex);
            model.addAttribute("error", ex.getCause().getMessage());
            return null;
        });
        return "home";
    }

    @GetMapping("/delete-all")
    public String deleteAllMedia(Model model) {
        mediaService.deleteAllMedia();
        return "home";
    }
}
