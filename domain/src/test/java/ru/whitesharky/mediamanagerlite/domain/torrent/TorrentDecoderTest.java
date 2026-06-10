package ru.whitesharky.mediamanagerlite.domain.torrent;

import com.dampcake.bencode.Bencode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.*;

class TorrentDecoderTest {

    private static final Bencode BENCODE = new Bencode(true);
    private Path tempDir;

    @BeforeEach
    void setup(@TempDir Path tempDir) {
        this.tempDir = tempDir;
    }

    // ==================== Helper Methods ====================

    private Path writeTorrentFile(Map<String, Object> dict) throws IOException {
        byte[] encoded = BENCODE.encode(dict);
        Path file = tempDir.resolve("test.torrent");
        Files.write(file, encoded);
        return file;
    }

    private Map<String, Object> buildMultiFileTorrentDict(String name, List<String[]> filePaths) {
        List<Map<String, Object>> files = filePaths.stream()
            .map(path -> {
                Map<String, Object> fileEntry = new HashMap<>();
                fileEntry.put("length", 1024L);
                fileEntry.put("path", Arrays.stream(path)
                    .map(s -> ByteBuffer.wrap(s.getBytes(StandardCharsets.UTF_8)))
                    .collect(Collectors.toList()));
                return fileEntry;
            })
            .collect(Collectors.toList());

        Map<String, Object> info = new HashMap<>();
        info.put("name", ByteBuffer.wrap(name.getBytes(StandardCharsets.UTF_8)));
        info.put("files", files);
        info.put("piece length", 16384L);
        info.put("pieces", ByteBuffer.wrap(new byte[20]));

        Map<String, Object> root = new HashMap<>();
        root.put("info", info);
        return root;
    }

    private Map<String, Object> buildSingleFileTorrentDict(String name, long length) {
        Map<String, Object> info = new HashMap<>();
        info.put("name", ByteBuffer.wrap(name.getBytes(StandardCharsets.UTF_8)));
        info.put("length", length);
        info.put("piece length", 16384L);
        info.put("pieces", ByteBuffer.wrap(new byte[20]));

        Map<String, Object> root = new HashMap<>();
        root.put("info", info);
        return root;
    }

    private Map<String, Object> buildMultiFileTorrentDictWithUtf8Path(String name, List<Map<String, Object>> fileEntries) {
        Map<String, Object> info = new HashMap<>();
        info.put("name", ByteBuffer.wrap(name.getBytes(StandardCharsets.UTF_8)));
        info.put("files", fileEntries);
        info.put("piece length", 16384L);
        info.put("pieces", ByteBuffer.wrap(new byte[20]));

        Map<String, Object> root = new HashMap<>();
        root.put("info", info);
        return root;
    }

    // ==================== Phase 1: Priority Determination (via getFileList) ====================

    @Test
    void getFileList_normalVideoFile_normalPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"Test File 01.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.NORMAL);
    }

    @Test
    void getFileList_bonusFolderFile_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"bonus", "extra.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.SKIP);
    }

    @Test
    void getFileList_scansFolderFile_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"scans", "cover.jpg"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.SKIP);
    }

    @Test
    void getFileList_ncFolderFile_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"nc", "opening.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.SKIP);
    }

    @Test
    void getFileList_dvdMenuFolderFile_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"dvd menu", "menu.vob"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.SKIP);
    }

    @Test
    void getFileList_caseInsensitiveBonus_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"BONUS", "extra.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.SKIP);
    }

    @Test
    void getFileList_caseInsensitiveScans_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"Scans", "cover.jpg"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.SKIP);
    }

    @Test
    void getFileList_bonusInMiddleOfPath_normalPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"folder", "bonus", "file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.NORMAL);
    }

    @Test
    void getFileList_subfolderInBonus_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"bonus", "sub", "file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.SKIP);
    }

    @Test
    void getFileList_audioFile_normalPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"Rus Sound", "Dub1", "file.mka"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.NORMAL);
    }

    @Test
    void getFileList_subtitleFile_normalPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"Rus Sub", "Sub1", "file.ass"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.NORMAL);
    }

    @Test
    void getFileList_specialsFolder_normalPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"Specials", "file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getPriority()).isEqualTo(FilePriority.NORMAL);
    }

    // ==================== Phase 2: Hash Computation ====================

    @Test
    void getTorrentHash_validDictionary_returnsCorrectHash() {
        Map<String, Object> dict = buildSingleFileTorrentDict("test.mkv", 1024L);

        String hash = TorrentDecoder.getTorrentHash(dict);

        assertThat(hash).isNotNull();
        assertThat(hash).hasSize(40);
    }

    @Test
    void getTorrentHash_sameDictionary_returnsSameHash() {
        Map<String, Object> dict = buildSingleFileTorrentDict("test.mkv", 1024L);

        String hash1 = TorrentDecoder.getTorrentHash(dict);
        String hash2 = TorrentDecoder.getTorrentHash(dict);

        assertThat(hash1).isEqualTo(hash2);
    }

    @Test
    void getTorrentHash_differentDictionaries_returnsDifferentHash() {
        Map<String, Object> dict1 = buildSingleFileTorrentDict("test1.mkv", 1024L);
        Map<String, Object> dict2 = buildSingleFileTorrentDict("test2.mkv", 2048L);

        String hash1 = TorrentDecoder.getTorrentHash(dict1);
        String hash2 = TorrentDecoder.getTorrentHash(dict2);

        assertThat(hash1).isNotEqualTo(hash2);
    }

    @Test
    void getTorrentHash_hashIs40CharHex() {
        Map<String, Object> dict = buildSingleFileTorrentDict("test.mkv", 1024L);

        String hash = TorrentDecoder.getTorrentHash(dict);

        assertThat(hash).matches("[a-f0-9]{40}");
    }

    @Test
    void getTorrentHash_sameContentInDifferentRoot_returnsSameHash() {
        Map<String, Object> dict1 = buildSingleFileTorrentDict("known.mkv", 1024L);
        dict1.put("creation date", 1234567890L);

        Map<String, Object> dict2 = buildSingleFileTorrentDict("known.mkv", 1024L);
        dict2.put("created by", "DifferentClient");

        String hash1 = TorrentDecoder.getTorrentHash(dict1);
        String hash2 = TorrentDecoder.getTorrentHash(dict2);

        // Hash is computed only from info dictionary, so different top-level keys shouldn't matter
        assertThat(hash1).isEqualTo(hash2);
    }

    @Test
    void getTorrentHash_missingInfoKey_throwsNullPointerException() {
        Map<String, Object> dict = new HashMap<>();

        assertThatThrownBy(() -> TorrentDecoder.getTorrentHash(dict))
            .isInstanceOf(NullPointerException.class);
    }

    // ==================== Phase 3: File List Extraction - Multi-File ====================

    @Test
    void getFileList_multiFileTorrent_returnsAllFiles() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"file1.mkv"},
            new String[]{"file2.mkv"},
            new String[]{"file3.mkv"},
            new String[]{"file4.mkv"},
            new String[]{"file5.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(5);
    }

    @Test
    void getFileList_multiFileTorrent_sortedByName() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"zebra.mkv"},
            new String[]{"alpha.mkv"},
            new String[]{"middle.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        List<String> names = result.stream()
            .map(TorrentContentFile::getName)
            .collect(Collectors.toList());
        assertThat(names).containsExactly("alpha.mkv", "middle.mkv", "zebra.mkv");
    }

    @Test
    void getFileList_multiFileTorrent_correctIndexes() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"file1.mkv"},
            new String[]{"file2.mkv"},
            new String[]{"file3.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        List<Integer> indexes = result.stream()
            .map(TorrentContentFile::getIndex)
            .collect(Collectors.toList());
        assertThat(indexes).containsExactly(0, 1, 2);
    }

    @Test
    void getFileList_multiFileTorrent_correctNames() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"folder", "subfolder", "file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        String expectedName = "folder" + File.separator + "subfolder" + File.separator + "file.mkv";
        assertThat(result.first().getName()).isEqualTo(expectedName);
    }

    @Test
    void getFileList_multiFileTorrent_allNormalPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"video1.mkv"},
            new String[]{"video2.mkv"},
            new String[]{"video3.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).allMatch(f -> f.getPriority() == FilePriority.NORMAL);
    }

    @Test
    void getFileList_multiFileTorrentWithBonus_skipPriority() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"bonus", "extra.mkv"},
            new String[]{"scans", "cover.jpg"},
            new String[]{"nc", "opening.mkv"},
            new String[]{"dvd menu", "menu.vob"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).allMatch(f -> f.getPriority() == FilePriority.SKIP);
    }

    @Test
    void getFileList_usesUtf8PathWhenAvailable() {
        List<Map<String, Object>> fileEntries = new ArrayList<>();
        Map<String, Object> fileEntry = new HashMap<>();
        fileEntry.put("length", 1024L);
        fileEntry.put("path", List.of(ByteBuffer.wrap("old_name.mkv".getBytes(StandardCharsets.UTF_8))));
        fileEntry.put("path.utf-8", List.of(ByteBuffer.wrap("new_name.mkv".getBytes(StandardCharsets.UTF_8))));
        fileEntries.add(fileEntry);

        Map<String, Object> dict = buildMultiFileTorrentDictWithUtf8Path("TestTorrent", fileEntries);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getName()).isEqualTo("new_name.mkv");
    }

    @Test
    void getFileList_fallsBackToPathKey() {
        List<Map<String, Object>> fileEntries = new ArrayList<>();
        Map<String, Object> fileEntry = new HashMap<>();
        fileEntry.put("length", 1024L);
        fileEntry.put("path", List.of(ByteBuffer.wrap("fallback_name.mkv".getBytes(StandardCharsets.UTF_8))));
        fileEntries.add(fileEntry);

        Map<String, Object> dict = buildMultiFileTorrentDictWithUtf8Path("TestTorrent", fileEntries);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
        assertThat(result.first().getName()).isEqualTo("fallback_name.mkv");
    }

    @Test
    void getFileList_largeTorrent_correctCount() {
        List<String[]> filePaths = new ArrayList<>();
        for (int i = 0; i < 350; i++) {
            filePaths.add(new String[]{"file" + i + ".mkv"});
        }
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(350);
    }

    // ==================== Phase 3: File List Extraction - Single-File ====================

    @Test
    void getFileList_singleFileTorrent_returnsSingleElement() {
        Map<String, Object> dict = buildSingleFileTorrentDict("movie.mkv", 1024L);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result).hasSize(1);
    }

    @Test
    void getFileList_singleFileTorrent_correctName() {
        Map<String, Object> dict = buildSingleFileTorrentDict("movie.mkv", 1024L);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result.first().getName()).isEqualTo("movie.mkv");
    }

    @Test
    void getFileList_singleFileTorrent_indexIsZero() {
        Map<String, Object> dict = buildSingleFileTorrentDict("movie.mkv", 1024L);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result.first().getIndex()).isEqualTo(0);
    }

    @Test
    void getFileList_singleFileTorrent_normalPriority() {
        Map<String, Object> dict = buildSingleFileTorrentDict("movie.mkv", 1024L);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result.first().getPriority()).isEqualTo(FilePriority.NORMAL);
    }

    // ==================== Phase 3: File List Extraction - Edge Cases ====================

    @Test
    void getFileList_emptyFilesList_emptyTreeSet() {
        Map<String, Object> info = new HashMap<>();
        info.put("name", ByteBuffer.wrap("TestTorrent".getBytes(StandardCharsets.UTF_8)));
        info.put("files", new ArrayList<>());
        info.put("piece length", 16384L);
        info.put("pieces", ByteBuffer.wrap(new byte[20]));

        Map<String, Object> root = new HashMap<>();
        root.put("info", info);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(root);

        assertThat(result).isEmpty();
    }

    @Test
    void getFileList_missingInfoKey_throwsNullPointerException() {
        Map<String, Object> dict = new HashMap<>();

        assertThatThrownBy(() -> TorrentDecoder.getFileList(dict))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void getFileList_deeplyNestedPath_correctSeparator() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"level1", "level2", "level3", "file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        String expectedName = "level1" + File.separator + "level2" + File.separator + "level3" + File.separator + "file.mkv";
        assertThat(result.first().getName()).isEqualTo(expectedName);
    }

    // ==================== Phase 4: File I/O (loadDictionary) ====================

    @SuppressWarnings("unchecked")
    @Test
    void loadDictionary_validMultiFileTorrent_returnsDictionary() throws IOException {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"file1.mkv"},
            new String[]{"file2.mkv"}
        );
        Map<String, Object> originalDict = buildMultiFileTorrentDict("TestTorrent", filePaths);
        Path torrentFile = writeTorrentFile(originalDict);

        Map<String, Object> result = TorrentDecoder.loadDictionary(torrentFile);

        assertThat(result).isNotNull();
        assertThat(result).containsKey("info");
        Map<String, Object> info = (Map<String, Object>) result.get("info");
        assertThat(info).containsKey("files");
    }

    @SuppressWarnings("unchecked")
    @Test
    void loadDictionary_validSingleFileTorrent_returnsDictionary() throws IOException {
        Map<String, Object> originalDict = buildSingleFileTorrentDict("movie.mkv", 1024L);
        Path torrentFile = writeTorrentFile(originalDict);

        Map<String, Object> result = TorrentDecoder.loadDictionary(torrentFile);

        assertThat(result).isNotNull();
        assertThat(result).containsKey("info");
        Map<String, Object> info = (Map<String, Object>) result.get("info");
        assertThat(info).containsKey("name");
        assertThat(info).containsKey("length");
        assertThat(info).doesNotContainKey("files");
    }

    @Test
    void loadDictionary_nonExistentFile_throwsRuntimeException() {
        Path nonExistent = tempDir.resolve("nonexistent.torrent");

        assertThatThrownBy(() -> TorrentDecoder.loadDictionary(nonExistent))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("nonexistent.torrent")
            .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void loadDictionary_corruptedFile_throwsException() throws IOException {
        Path corruptedFile = tempDir.resolve("corrupted.torrent");
        Files.write(corruptedFile, new byte[]{0x01, 0x02, 0x03, 0x04, 0x05});

        assertThatThrownBy(() -> TorrentDecoder.loadDictionary(corruptedFile))
            .isInstanceOf(Exception.class);
    }

    @Test
    void loadDictionary_emptyFile_throwsException() throws IOException {
        Path emptyFile = tempDir.resolve("empty.torrent");
        Files.write(emptyFile, new byte[0]);

        assertThatThrownBy(() -> TorrentDecoder.loadDictionary(emptyFile))
            .isInstanceOf(Exception.class);
    }

    @Test
    void loadDictionary_containsExpectedTopLevelKeys() throws IOException {
        Map<String, Object> originalDict = buildSingleFileTorrentDict("test.mkv", 1024L);
        originalDict.put("creation date", System.currentTimeMillis() / 1000);
        originalDict.put("created by", "TestClient");
        Path torrentFile = writeTorrentFile(originalDict);

        Map<String, Object> result = TorrentDecoder.loadDictionary(torrentFile);

        assertThat(result).containsKey("info");
        assertThat(result).containsKey("creation date");
        assertThat(result).containsKey("created by");
    }

    @SuppressWarnings("unchecked")
    @Test
    void loadDictionary_infoDictionaryContainsExpectedKeys() throws IOException {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"file1.mkv"}
        );
        Map<String, Object> originalDict = buildMultiFileTorrentDict("TestTorrent", filePaths);
        Path torrentFile = writeTorrentFile(originalDict);

        Map<String, Object> result = TorrentDecoder.loadDictionary(torrentFile);

        Map<String, Object> info = (Map<String, Object>) result.get("info");
        assertThat(info).containsKey("files");
        assertThat(info).containsKey("name");
        assertThat(info).containsKey("piece length");
        assertThat(info).containsKey("pieces");
    }

    // ==================== Additional Tests for Path Construction ====================

    @Test
    void getFileList_singleSegmentPath_correctName() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        assertThat(result.first().getName()).isEqualTo("file.mkv");
    }

    @Test
    void getFileList_multiSegmentPath_correctName() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"folder", "file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        String expectedName = "folder" + File.separator + "file.mkv";
        assertThat(result.first().getName()).isEqualTo(expectedName);
    }

    @Test
    void getFileList_utf8Characters_correctlyDecoded() {
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"Надписи", "file.mkv"}
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        String expectedName = "Надписи" + File.separator + "file.mkv";
        assertThat(result.first().getName()).isEqualTo(expectedName);
    }

    @Test
    void getFileList_indexPreserved_correctIndex() {
        // Use non-alphabetical names so index order differs from sorted name order
        List<String[]> filePaths = List.<String[]>of(
            new String[]{"zebra.mkv"},   // index 0 in torrent, but last alphabetically
            new String[]{"alpha.mkv"},   // index 1 in torrent, but first alphabetically
            new String[]{"middle.mkv"}   // index 2 in torrent
        );
        Map<String, Object> dict = buildMultiFileTorrentDict("TestTorrent", filePaths);

        TreeSet<TorrentContentFile> result = TorrentDecoder.getFileList(dict);

        // TreeSet is sorted by name, but indexes should reflect original insertion order
        List<TorrentContentFile> sorted = new ArrayList<>(result);
        assertThat(sorted.get(0).getName()).isEqualTo("alpha.mkv");
        assertThat(sorted.get(0).getIndex()).isEqualTo(1);  // was 2nd in torrent files list
        assertThat(sorted.get(1).getName()).isEqualTo("middle.mkv");
        assertThat(sorted.get(1).getIndex()).isEqualTo(2);  // was 3rd in torrent files list
        assertThat(sorted.get(2).getName()).isEqualTo("zebra.mkv");
        assertThat(sorted.get(2).getIndex()).isEqualTo(0);  // was 1st in torrent files list
    }
}
