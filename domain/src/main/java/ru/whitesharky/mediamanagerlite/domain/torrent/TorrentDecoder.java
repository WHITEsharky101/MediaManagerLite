package ru.whitesharky.mediamanagerlite.domain.torrent;

import com.dampcake.bencode.Bencode;
import com.dampcake.bencode.Type;
import org.apache.commons.codec.digest.DigestUtils;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

public class TorrentDecoder {
    private static final Bencode BENCODE = new Bencode(true);

    public static Map<String, Object> loadDictionary(Path torrentPath) {
        try {
            byte[] file = Files.readAllBytes(torrentPath);
            return BENCODE.decode(file, Type.DICTIONARY);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read torrent file: " + torrentPath, e);
        }
    }

    public static String getTorrentHash(Map<String, Object> dictionary) {
        Map<?, ?> infoDictionary = getInfoDictionary(dictionary);
        byte[] encodedInfo = BENCODE.encode(infoDictionary);
        return DigestUtils.sha1Hex(encodedInfo);
    }

    private static Map<String, Object> getInfoDictionary(Map<String, Object> dictionary) {
        return (Map<String, Object>) dictionary.get("info");
    }

    public static TreeSet<TorrentContentFile> getFileList(Map<String, Object> dictionary) {
        Map<String, Object> infoDict = getInfoDictionary(dictionary);
        List<Map<String, Object>> filesDict = (List<Map<String, Object>>) infoDict.get("files");
        if (filesDict == null) {
            ByteBuffer filesDict1 = (ByteBuffer) infoDict.get("name");
            TorrentContentFile torrentContentFile =
                    getTorrentContentFile(List.of(filesDict1), 0);
            return new TreeSet<>(Comparator.comparing(TorrentContentFile::getName)){{add(torrentContentFile);}};
        }
        return getTorrentContent(filesDict);
    }

    private static TreeSet<TorrentContentFile> getTorrentContent(List<Map<String, Object>> filesDict) {
        TreeSet<TorrentContentFile> fileList = new TreeSet<>(Comparator.comparing(TorrentContentFile::getName));
        AtomicInteger index = new AtomicInteger();

        filesDict.forEach(map -> {
            String key = map.containsKey("path.utf-8") ? "path.utf-8" : "path";
            map.entrySet()
                    .stream()
                    .filter(entry -> entry.getKey().equals(key))
                    .forEach(path -> {
                        List<ByteBuffer> byteList = (List<ByteBuffer>) path.getValue();
                        fileList.add(getTorrentContentFile(byteList, index.getAndIncrement()));
                    });
        });
        return fileList;
    }

    private static TorrentContentFile getTorrentContentFile(List<ByteBuffer> byteList, int index) {
        String fileName = byteList.stream()
                .map(buffer -> new String(buffer.array(), StandardCharsets.UTF_8))
                .collect(Collectors.joining(File.separator));
        TorrentContentFile torrentContentFile = new TorrentContentFile();
        torrentContentFile.setName(fileName);
        torrentContentFile.setPriority(determineFilePriority(fileName));
        torrentContentFile.setIndex(index);
        return torrentContentFile;
    }

    private static FilePriority determineFilePriority(String fileName) {
        if (fileName.matches("(?i)^(bonus|scans|nc|dvd menu)[\\\\/].*")) {
            return FilePriority.SKIP;
        }
        return FilePriority.NORMAL;
    }
}
