package ru.whitesharky.mediamanagerlite.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import ru.whitesharky.mediamanagerlite.adapter.dto.*;
import ru.whitesharky.mediamanagerlite.domain.UserSettings;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.Dub;
import ru.whitesharky.mediamanagerlite.service.media.MediaNamingService;
import ru.whitesharky.mediamanagerlite.service.media.MediaService;
import ru.whitesharky.mediamanagerlite.service.qbittorrent.QBitService;
import ru.whitesharky.mediamanagerlite.service.settings.SettingsService;

import java.io.File;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Controller
@Slf4j
@RequiredArgsConstructor
public class QBitController {
    private final SettingsService settingsService;
    private final QBitService qBitService;
    private final MediaService mediaService;
    private final MediaNamingService mediaNamingService;
    @Value("${pref.domain}")
    private String domain;

    @GetMapping("/qbittorrent")
    public String showTorrentControlForm(Model model) {
        UserSettings settings = settingsService.findCurrentSettings();
        Map<File, String> torrentFiles = listTorrentFiles(settings.getTorrentsPath());
        List<Dub> dubs = settingsService.findAllDubs().stream().filter(dub -> !dub.isHide()).toList();
        List<Category> categories = settingsService.getCategories();
        List<MediaDto> medias = mediaService.findAllMediaWithLatestSeason()
                .stream().map(MediaDto::from).toList();
        model.addAttribute("medias", medias);
        model.addAttribute("torrentFiles", torrentFiles);
        model.addAttribute("settings", settings);
        model.addAttribute("categories", categories);
        model.addAttribute("dubs", dubs);
        return "qbittorrent";
    }

    private Map<File, String> listTorrentFiles(String dir) {
        File directory = new File(dir);
        if (!directory.exists() || !directory.isDirectory()) {
            return Collections.emptyMap();
        }

        return Arrays.stream(directory.listFiles())
                .filter(file -> file.isFile() && file.getName().endsWith(".torrent"))
                .collect(Collectors.toMap(File::getAbsoluteFile, File::getName, (key1, key2) -> key1, TreeMap::new));
    }

    @PostMapping("/qbittorrent/rename")
    public String renameTorrentFiles(@RequestParam(value = "torrentName", required = false) String torrentName) {
        // qBitService.renameIncorrectFilesInTorrentByName(torrentName);
        return "redirect:" + domain + "/qbittorrent";
    }

    @PostMapping("/qbittorrent/add")
    public String addTorrents(@ModelAttribute MediasDto mediasDto, Model model) {
        List<MediaDto> mediaList = mapToMediaDto(mediasDto);
        try {
            qBitService.addAndProcessTorrents(mediaList);
        } catch (Exception e) {
            log.error("Error adding torrents: ", e);
            model.addAttribute("error", "Error adding torrents: " + e.getMessage());
            return "/qbittorrent";
        }
        return "redirect:" + domain + "/qbittorrent";
    }

    private List<MediaDto> mapToMediaDto(MediasDto mediasDto) {
        Pattern forbiddenChars = Pattern.compile("[|/\\\\<>?!:\"*]");
        String libPath = settingsService.findCurrentSettings()
                .getLibPath()
                .stream()
                .findFirst()
                .orElse("");

        List<MediaDto> result = new ArrayList<>(mediasDto.getMediaDTO().values());
        result.forEach(media -> {
            if (media.getDubs() != null && !media.getDubs().isEmpty() && !media.getSeasons().isEmpty()) {
                String[] dubsArr = media.getDubs().split("\\r?\\n");
                var dubsList = Arrays.stream(dubsArr)
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(settingsService::findOrCreateDubByName)
                        .toList();
                media.getSeasons().getFirst().setDubs(dubsList);
            }

            String newName = forbiddenChars.matcher(media.getName()).replaceAll("").trim();
            media.setName(newName);
            media.setCleanName(mediaNamingService.makeCleanName(newName));
            media.setPath(libPath);
        });
        return result;
    }
}