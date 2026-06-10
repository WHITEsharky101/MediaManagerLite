package ru.whitesharky.mediamanagerlite.service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.whitesharky.mediamanagerlite.adapter.api.QBitAPI;
import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.domain.UserSettings;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.CategoryType;
import ru.whitesharky.mediamanagerlite.domain.media.MediaSeason;
import ru.whitesharky.mediamanagerlite.domain.torrent.*;
import ru.whitesharky.mediamanagerlite.service.media.MediaNamingService;
import ru.whitesharky.mediamanagerlite.service.media.MediaService;
import ru.whitesharky.mediamanagerlite.service.qbittorrent.QBitAddTorrentException;
import ru.whitesharky.mediamanagerlite.service.qbittorrent.QBitServiceImpl;
import ru.whitesharky.mediamanagerlite.service.settings.SettingsService;

import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QBitServiceImplTest {

    @Mock SettingsService settingsService;
    @Mock MediaService mediaService;
    @Mock MediaNamingService mediaNamingService;

    QBitAPI qBitAPI;
    QBitServiceImpl qBitService;
    HashMap<String, CompletableFuture<List<Torrent>>> completedTorrents;

    @BeforeEach
    void setup() {
        qBitAPI = mock(QBitAPI.class);
        completedTorrents = new HashMap<>();
        qBitService = spy(new QBitServiceImpl(settingsService, mediaService, mediaNamingService, completedTorrents));
        lenient().doReturn(qBitAPI).when(qBitService).getApi();
    }

    // ========================================================================
    // Phase 1: Simple Methods
    // ========================================================================

    @Nested
    @DisplayName("getApi() - Lazy Initialization")
    class GetApiTests {

        @Test
        @DisplayName("1.1 getApi when null creates new instance from settings")
        void getApi_whenNull_createsNewInstance() {
            // Use a non-spy instance to test real getApi() behavior
            UserSettings settings = createUserSettings();
            when(settingsService.findCurrentSettings()).thenReturn(settings);

            QBitServiceImpl realService = new QBitServiceImpl(
                    settingsService, mediaService, mediaNamingService, new HashMap<>());

            QBitAPI result = realService.getApi();

            assertNotNull(result);
            verify(settingsService).findCurrentSettings();
        }

        @Test
        @DisplayName("1.2 getApi when not null returns existing instance")
        void getApi_whenNotNull_returnsExisting() {
            UserSettings settings = createUserSettings();
            when(settingsService.findCurrentSettings()).thenReturn(settings);

            QBitServiceImpl realService = new QBitServiceImpl(
                    settingsService, mediaService, mediaNamingService, new HashMap<>());

            QBitAPI first = realService.getApi();
            QBitAPI second = realService.getApi();

            assertSame(first, second);
            // settingsService called only once during first getApi() call
            verify(settingsService, times(1)).findCurrentSettings();
        }
    }

    @Nested
    @DisplayName("reloadAPI() - Force Reinitialization")
    class ReloadApiTests {

        @Test
        @DisplayName("2.1 reloadAPI creates new instance from settings")
        void reloadAPI_createsNewInstance() {
            UserSettings settings = createUserSettings();
            when(settingsService.findCurrentSettings()).thenReturn(settings);

            qBitService.reloadAPI();

            verify(settingsService).findCurrentSettings();
        }

        @Test
        @DisplayName("2.2 reloadAPI replaces existing API")
        void reloadAPI_replacesExistingApi() {
            UserSettings settings = createUserSettings();
            when(settingsService.findCurrentSettings()).thenReturn(settings);

            // Use a non-spy instance to test real reloadAPI() behavior
            QBitServiceImpl realService = new QBitServiceImpl(
                    settingsService, mediaService, mediaNamingService, new HashMap<>());

            QBitAPI beforeReload = realService.getApi();
            realService.reloadAPI();
            QBitAPI afterReload = realService.getApi();

            assertNotSame(beforeReload, afterReload);
            // settingsService called once for getApi() and once for reloadAPI()
            verify(settingsService, times(2)).findCurrentSettings();
        }
    }

    // ========================================================================
    // Phase 2: API-Dependent Methods
    // ========================================================================

    @Nested
    @DisplayName("skipUnnecessaryFiles() - Set File Priority")
    class SkipUnnecessaryFilesTests {

        @Test
        @DisplayName("3.1 no files to skip returns completed future")
        void skipUnnecessaryFiles_noFilesToSkip_completedFuture() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            TorrentContentFile normalFile = createTorrentContentFile("video.mkv", FilePriority.NORMAL, 0);
            media.setDefaultContentList(List.of(normalFile));
            media.setTorrentHash("testHash");

            CompletableFuture<Void> result = qBitService.skipUnnecessaryFiles(media);

            assertTrue(result.isDone());
            assertFalse(result.isCompletedExceptionally());
            verify(qBitAPI, never()).setFilePriority(anyString(), anySet(), anyInt());
        }

        @Test
        @DisplayName("3.2 API returns 200 returns completed future")
        void skipUnnecessaryFiles_apiReturns200_completedFuture() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            TorrentContentFile skipFile = createTorrentContentFile("bonus/extra.mkv", FilePriority.SKIP, 0);
            media.setDefaultContentList(List.of(skipFile));
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.setFilePriority(eq("testHash"), anySet(), eq(0)))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.skipUnnecessaryFiles(media);

            assertTrue(result.isDone());
            assertFalse(result.isCompletedExceptionally());
        }

        @Test
        @DisplayName("3.3 API returns non-200 returns failed future")
        void skipUnnecessaryFiles_apiReturnsNon200_failedFuture() {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            TorrentContentFile skipFile = createTorrentContentFile("bonus/extra.mkv", FilePriority.SKIP, 0);
            media.setDefaultContentList(List.of(skipFile));
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(400, "Bad Request");
            when(qBitAPI.setFilePriority(eq("testHash"), anySet(), eq(0)))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.skipUnnecessaryFiles(media);

            assertTrue(result.isCompletedExceptionally());
            ExecutionException ex = assertThrows(ExecutionException.class, result::get);
            assertInstanceOf(QBitAddTorrentException.class, ex.getCause());
        }

        @Test
        @DisplayName("3.4 API returns Fails. returns failed future")
        void skipUnnecessaryFiles_apiReturnsFails_failedFuture() {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            TorrentContentFile skipFile = createTorrentContentFile("bonus/extra.mkv", FilePriority.SKIP, 0);
            media.setDefaultContentList(List.of(skipFile));
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "Fails.");
            when(qBitAPI.setFilePriority(eq("testHash"), anySet(), eq(0)))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.skipUnnecessaryFiles(media);

            assertTrue(result.isCompletedExceptionally());
        }

        @Test
        @DisplayName("3.5 multiple skip files all indexes sent to API")
        void skipUnnecessaryFiles_multipleSkipFiles_allIndexesSent() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            TorrentContentFile skip1 = createTorrentContentFile("bonus/a.mkv", FilePriority.SKIP, 0);
            TorrentContentFile skip2 = createTorrentContentFile("scans/b.mkv", FilePriority.SKIP, 2);
            TorrentContentFile skip3 = createTorrentContentFile("nc/c.mkv", FilePriority.SKIP, 5);
            TorrentContentFile normal = createTorrentContentFile("video.mkv", FilePriority.NORMAL, 1);
            media.setDefaultContentList(List.of(skip1, skip2, skip3, normal));
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.setFilePriority(eq("testHash"), anySet(), eq(0)))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.skipUnnecessaryFiles(media);

            assertTrue(result.isDone());
            assertFalse(result.isCompletedExceptionally());

            @SuppressWarnings("unchecked")
            var captor = org.mockito.ArgumentCaptor.forClass(Set.class);
            verify(qBitAPI).setFilePriority(eq("testHash"), captor.capture(), eq(0));
            Set<Integer> capturedIndexes = captor.getValue();
            assertEquals(3, capturedIndexes.size());
            assertTrue(capturedIndexes.containsAll(Set.of(0, 2, 5)));
        }
    }

    @Nested
    @DisplayName("renameTorrentFiles() - Rename Files via API")
    class RenameTorrentFilesTests {

        @Test
        @DisplayName("4.1 null renameMap returns completed future")
        void renameTorrentFiles_nullMap_completedFuture() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setFileRenameMap(null);
            media.setTorrentHash("testHash");

            CompletableFuture<Void> result = qBitService.renameTorrentFiles(media);

            assertTrue(result.isDone());
            assertFalse(result.isCompletedExceptionally());
            verify(qBitAPI, never()).renameTorrentFile(anyString(), anyString(), anyString());
        }

        @Test
        @DisplayName("4.2 empty renameMap returns completed future")
        void renameTorrentFiles_emptyMap_completedFuture() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setFileRenameMap(Collections.emptyMap());
            media.setTorrentHash("testHash");

            CompletableFuture<Void> result = qBitService.renameTorrentFiles(media);

            assertTrue(result.isDone());
            assertFalse(result.isCompletedExceptionally());
        }

        @Test
        @DisplayName("4.3 single file rename succeeds")
        void renameTorrentFiles_singleFileSuccess() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setFileRenameMap(Map.of("old.mkv", "new.mkv"));
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.renameTorrentFile("testHash", "old.mkv", "new.mkv"))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.renameTorrentFiles(media);

            assertTrue(result.isDone());
            assertFalse(result.isCompletedExceptionally());
        }

        @Test
        @DisplayName("4.4 single file rename fails with non-200")
        void renameTorrentFiles_singleFileFailNon200() {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setFileRenameMap(Map.of("old.mkv", "new.mkv"));
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(409, "Conflict");
            when(qBitAPI.renameTorrentFile("testHash", "old.mkv", "new.mkv"))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.renameTorrentFiles(media);

            assertTrue(result.isCompletedExceptionally());
            ExecutionException ex = assertThrows(ExecutionException.class, result::get);
            assertInstanceOf(QBitAddTorrentException.class, ex.getCause());
            assertTrue(ex.getCause().getMessage().contains("409"));
        }

        @Test
        @DisplayName("4.5 single file rename returns Fails. body")
        void renameTorrentFiles_singleFileFailFailsBody() {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setFileRenameMap(Map.of("old.mkv", "new.mkv"));
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "Fails.");
            when(qBitAPI.renameTorrentFile("testHash", "old.mkv", "new.mkv"))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.renameTorrentFiles(media);

            assertTrue(result.isCompletedExceptionally());
        }

        @Test
        @DisplayName("4.6 multiple files all succeed")
        void renameTorrentFiles_multipleFilesAllSuccess() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            Map<String, String> renameMap = new LinkedHashMap<>();
            renameMap.put("file1.mkv", "renamed1.mkv");
            renameMap.put("file2.mkv", "renamed2.mkv");
            renameMap.put("file3.mkv", "renamed3.mkv");
            media.setFileRenameMap(renameMap);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.renameTorrentFile(eq("testHash"), anyString(), anyString()))
                    .thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<Void> result = qBitService.renameTorrentFiles(media);

            assertTrue(result.isDone());
            assertFalse(result.isCompletedExceptionally());
            verify(qBitAPI, times(3)).renameTorrentFile(eq("testHash"), anyString(), anyString());
        }

        @Test
        @DisplayName("4.7 multiple files one fails")
        void renameTorrentFiles_multipleFilesOneFails() {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            Map<String, String> renameMap = new LinkedHashMap<>();
            renameMap.put("file1.mkv", "renamed1.mkv");
            renameMap.put("file2.mkv", "renamed2.mkv");
            media.setFileRenameMap(renameMap);
            media.setTorrentHash("testHash");

            HttpResponse<String> successResponse = createHttpResponse(200, "");
            HttpResponse<String> failResponse = createHttpResponse(500, "Error");

            when(qBitAPI.renameTorrentFile("testHash", "file1.mkv", "renamed1.mkv"))
                    .thenReturn(CompletableFuture.completedFuture(successResponse));
            when(qBitAPI.renameTorrentFile("testHash", "file2.mkv", "renamed2.mkv"))
                    .thenReturn(CompletableFuture.completedFuture(failResponse));

            CompletableFuture<Void> result = qBitService.renameTorrentFiles(media);

            assertTrue(result.isCompletedExceptionally());
        }
    }

    @Nested
    @DisplayName("getTorrentContent() - Parse Torrent Files")
    class GetTorrentContentTests {

        @Test
        @DisplayName("5.1 valid JSON parsed correctly")
        void getTorrentContent_validJson_parsedCorrectly() {
            String json = """
                    [
                      {"index": 0, "name": "video.mkv", "priority": 1, "progress": 0.5},
                      {"index": 1, "name": "audio.aac", "priority": 0, "progress": 0.0}
                    ]
                    """;
            HttpResponse<String> response = createHttpResponse(200, json);
            when(qBitAPI.getTorrentContent("testHash")).thenReturn(response);

            List<TorrentContentFile> result = qBitService.getTorrentContent("testHash");

            assertEquals(2, result.size());
        }

        @Test
        @DisplayName("5.2 empty JSON array returns empty list")
        void getTorrentContent_emptyArray_emptyList() {
            HttpResponse<String> response = createHttpResponse(200, "[]");
            when(qBitAPI.getTorrentContent("testHash")).thenReturn(response);

            List<TorrentContentFile> result = qBitService.getTorrentContent("testHash");

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("5.3 invalid JSON throws RuntimeException")
        void getTorrentContent_invalidJson_throwsRuntimeException() {
            HttpResponse<String> response = createHttpResponse(200, "not valid json");
            when(qBitAPI.getTorrentContent("testHash")).thenReturn(response);

            assertThrows(RuntimeException.class, () -> qBitService.getTorrentContent("testHash"));
        }

        @Test
        @DisplayName("5.4 result sorted by name")
        void getTorrentContent_sortedByName() {
            String json = """
                    [
                      {"index": 1, "name": "zebra.mkv", "priority": 1, "progress": 0.0},
                      {"index": 0, "name": "alpha.mkv", "priority": 1, "progress": 0.0},
                      {"index": 2, "name": "middle.mkv", "priority": 1, "progress": 0.0}
                    ]
                    """;
            HttpResponse<String> response = createHttpResponse(200, json);
            when(qBitAPI.getTorrentContent("testHash")).thenReturn(response);

            List<TorrentContentFile> result = qBitService.getTorrentContent("testHash");

            assertEquals(3, result.size());
            assertEquals("alpha.mkv", result.get(0).getName());
            assertEquals("middle.mkv", result.get(1).getName());
            assertEquals("zebra.mkv", result.get(2).getName());
        }

        @Test
        @DisplayName("5.5 all fields mapped correctly")
        void getTorrentContent_allFieldsMapped() {
            String json = """
                    [{"index": 42, "name": "test.mkv", "priority": 6, "progress": 0.75}]
                    """;
            HttpResponse<String> response = createHttpResponse(200, json);
            when(qBitAPI.getTorrentContent("testHash")).thenReturn(response);

            List<TorrentContentFile> result = qBitService.getTorrentContent("testHash");

            assertEquals(1, result.size());
            TorrentContentFile file = result.getFirst();
            assertEquals(42, file.getIndex());
            assertEquals("test.mkv", file.getName());
            assertEquals(FilePriority.HIGH, file.getPriority());
            assertEquals(0.75f, file.getProgress(), 0.001f);
        }
    }

    @Nested
    @DisplayName("getTorrentList() - Fetch and Parse Torrent List")
    class GetTorrentListTests {

        @Test
        @DisplayName("9.1 valid response parsed correctly")
        void getTorrentList_validResponse_parsedCorrectly() throws Exception {
            String json = """
                    [
                      {"name": "Torrent1", "content_path": "/dl/Torrent1", "hash": "abc123",
                       "category": "Cat1", "added_on": 1700000000, "state": "downloading"},
                      {"name": "Torrent2", "content_path": "/dl/Torrent2", "hash": "def456",
                       "category": "Cat2", "added_on": 1700000001, "state": "uploading"}
                    ]
                    """;
            HttpResponse<String> response = createHttpResponse(200, json);
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            List<Torrent> result = qBitService.getTorrentList(Map.of("filter", "completed")).get(5, TimeUnit.SECONDS);

            assertEquals(2, result.size());
            assertEquals("Torrent1", result.get(0).getName());
            assertEquals("Torrent2", result.get(1).getName());
        }

        @Test
        @DisplayName("9.2 empty array returns empty list")
        void getTorrentList_emptyArray_emptyList() throws Exception {
            HttpResponse<String> response = createHttpResponse(200, "[]");
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            List<Torrent> result = qBitService.getTorrentList(Map.of()).get(5, TimeUnit.SECONDS);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("9.3 non-200 throws CompletionException with QBitAddTorrentException")
        void getTorrentList_non200_throwsCompletionException() {
            HttpResponse<String> response = createHttpResponse(500, "Server Error");
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<List<Torrent>> future = qBitService.getTorrentList(Map.of());

            ExecutionException ex = assertThrows(ExecutionException.class,
                    () -> future.get(5, TimeUnit.SECONDS));
            assertInstanceOf(QBitAddTorrentException.class, ex.getCause());
        }

        @Test
        @DisplayName("9.4 Fails. body throws CompletionException with QBitAddTorrentException")
        void getTorrentList_failsBody_throwsCompletionException() {
            HttpResponse<String> response = createHttpResponse(200, "Fails.");
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<List<Torrent>> future = qBitService.getTorrentList(Map.of());

            ExecutionException ex = assertThrows(ExecutionException.class,
                    () -> future.get(5, TimeUnit.SECONDS));
            assertInstanceOf(QBitAddTorrentException.class, ex.getCause());
        }

        @Test
        @DisplayName("9.5 invalid JSON throws RuntimeException")
        void getTorrentList_invalidJson_throwsRuntimeException() {
            HttpResponse<String> response = createHttpResponse(200, "not json");
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            CompletableFuture<List<Torrent>> future = qBitService.getTorrentList(Map.of());

            // The RuntimeException is wrapped in CompletionException
            ExecutionException ex = assertThrows(ExecutionException.class,
                    () -> future.get(5, TimeUnit.SECONDS));
            // RuntimeException wrapping JsonProcessingException
            assertInstanceOf(RuntimeException.class, ex.getCause());
        }

        @Test
        @DisplayName("9.6 all fields mapped correctly")
        void getTorrentList_allFieldsMapped() throws Exception {
            String json = """
                    [{"name": "TestTorrent", "content_path": "/downloads/TestTorrent",
                      "hash": "abc123", "category": "TestCategory", "added_on": 1700000000,
                      "state": "downloading"}]
                    """;
            HttpResponse<String> response = createHttpResponse(200, json);
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            List<Torrent> result = qBitService.getTorrentList(Map.of()).get(5, TimeUnit.SECONDS);

            assertEquals(1, result.size());
            Torrent t = result.getFirst();
            assertEquals("TestTorrent", t.getName());
            assertEquals("/downloads/TestTorrent", t.getPath());
            assertEquals("abc123", t.getHash());
            assertEquals("TestCategory", t.getCategory());
            assertEquals(1700000000, t.getAddDate());
            assertEquals(TorrentState.DOWNLOADING, t.getState());
        }

        @Test
        @DisplayName("9.7 state mapping for various state strings")
        void getTorrentList_stateMapping() throws Exception {
            String json = """
                    [
                      {"name": "T1", "content_path": "/p1", "hash": "h1", "category": "c", "added_on": 1, "state": "pausedUP"},
                      {"name": "T2", "content_path": "/p2", "hash": "h2", "category": "c", "added_on": 2, "state": "checkingResumeData"},
                      {"name": "T3", "content_path": "/p3", "hash": "h3", "category": "c", "added_on": 3, "state": "stalledDL"},
                      {"name": "T4", "content_path": "/p4", "hash": "h4", "category": "c", "added_on": 4, "state": "unknownState"}
                    ]
                    """;
            HttpResponse<String> response = createHttpResponse(200, json);
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            List<Torrent> result = qBitService.getTorrentList(Map.of()).get(5, TimeUnit.SECONDS);

            assertEquals(TorrentState.PAUSED_UP, result.get(0).getState());
            assertEquals(TorrentState.CHECKING_RESUME_DATA, result.get(1).getState());
            assertEquals(TorrentState.STALLED_DL, result.get(2).getState());
            assertEquals(TorrentState.UNKNOWN, result.get(3).getState());
        }

        @Test
        @DisplayName("9.8 getTorrentList() no-params delegates to empty map")
        void getTorrentList_noParams_delegatesToEmptyMap() throws Exception {
            HttpResponse<String> response = createHttpResponse(200, "[]");
            when(qBitAPI.getTorrentList(anyMap())).thenReturn(CompletableFuture.completedFuture(response));

            List<Torrent> result = qBitService.getTorrentList().get(5, TimeUnit.SECONDS);

            assertTrue(result.isEmpty());
            verify(qBitAPI).getTorrentList(anyMap());
        }
    }

    // ========================================================================
    // Phase 3: Methods Requiring Static Mocking + Orchestration
    // ========================================================================

    @Nested
    @DisplayName("makeRenameMaps() - Build Rename Maps")
    class MakeRenameMapsTests {

        @Test
        @DisplayName("6.1 single media sets contentList and renameMap")
        void makeRenameMaps_singleMedia_setsContentListAndRenameMap() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
                media.setTorrentPath(Path.of("test.torrent"));

                TorrentContentFile file1 = createTorrentContentFile("ep1.mkv", FilePriority.NORMAL, 0);
                TreeSet<TorrentContentFile> fileSet = new TreeSet<>(Comparator.comparing(TorrentContentFile::getName));
                fileSet.add(file1);

                Map<String, Object> dict = new HashMap<>();
                mockedDecoder.when(() -> TorrentDecoder.loadDictionary(any())).thenReturn(dict);
                mockedDecoder.when(() -> TorrentDecoder.getFileList(any())).thenReturn(fileSet);

                Map<String, String> renameMap = Map.of("ep1.mkv", "TestMedia S01E01.mkv");
                when(mediaNamingService.generateRenameMap(eq(media), anyList())).thenReturn(renameMap);

                List<MediaDto> result = qBitService.makeRenameMaps(List.of(media));

                assertEquals(1, result.size());
                assertNotNull(result.getFirst().getDefaultContentList());
                assertEquals(1, result.getFirst().getDefaultContentList().size());
                assertEquals(renameMap, result.getFirst().getFileRenameMap());
            }
        }

        @Test
        @DisplayName("6.2 multiple media all processed")
        void makeRenameMaps_multipleMedia_allProcessed() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media1 = createMediaDto("Media1", CategoryType.SERIES, 1);
                media1.setTorrentPath(Path.of("test1.torrent"));
                MediaDto media2 = createMediaDto("Media2", CategoryType.MOVIES, 0);
                media2.setTorrentPath(Path.of("test2.torrent"));
                MediaDto media3 = createMediaDto("Media3", CategoryType.SERIES, 2);
                media3.setTorrentPath(Path.of("test3.torrent"));

                TreeSet<TorrentContentFile> fileSet = new TreeSet<>(Comparator.comparing(TorrentContentFile::getName));
                fileSet.add(createTorrentContentFile("file.mkv", FilePriority.NORMAL, 0));

                mockedDecoder.when(() -> TorrentDecoder.loadDictionary(any())).thenReturn(new HashMap<>());
                mockedDecoder.when(() -> TorrentDecoder.getFileList(any())).thenReturn(fileSet);
                when(mediaNamingService.generateRenameMap(any(), anyList())).thenReturn(Map.of("a", "b"));

                List<MediaDto> result = qBitService.makeRenameMaps(List.of(media1, media2, media3));

                assertEquals(3, result.size());
                result.forEach(m -> {
                    assertNotNull(m.getDefaultContentList());
                    assertNotNull(m.getFileRenameMap());
                });
                verify(mediaNamingService, times(3)).generateRenameMap(any(), anyList());
            }
        }

        @Test
        @DisplayName("6.3 calls TorrentDecoder static methods")
        void makeRenameMaps_callsTorrentDecoder() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
                media.setTorrentPath(Path.of("test.torrent"));

                mockedDecoder.when(() -> TorrentDecoder.loadDictionary(any())).thenReturn(new HashMap<>());
                mockedDecoder.when(() -> TorrentDecoder.getFileList(any()))
                        .thenReturn(new TreeSet<>(Comparator.comparing(TorrentContentFile::getName)));
                when(mediaNamingService.generateRenameMap(any(), anyList())).thenReturn(Map.of());

                qBitService.makeRenameMaps(List.of(media));

                mockedDecoder.verify(() -> TorrentDecoder.loadDictionary(eq(Path.of("test.torrent"))));
                mockedDecoder.verify(() -> TorrentDecoder.getFileList(any()));
            }
        }

        @Test
        @DisplayName("6.4 calls namingService with correct args")
        void makeRenameMaps_callsNamingService() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
                media.setTorrentPath(Path.of("test.torrent"));

                TorrentContentFile file1 = createTorrentContentFile("ep1.mkv", FilePriority.NORMAL, 0);
                TreeSet<TorrentContentFile> fileSet = new TreeSet<>(Comparator.comparing(TorrentContentFile::getName));
                fileSet.add(file1);

                mockedDecoder.when(() -> TorrentDecoder.loadDictionary(any())).thenReturn(new HashMap<>());
                mockedDecoder.when(() -> TorrentDecoder.getFileList(any())).thenReturn(fileSet);
                when(mediaNamingService.generateRenameMap(any(), anyList())).thenReturn(Map.of());

                qBitService.makeRenameMaps(List.of(media));

                verify(mediaNamingService).generateRenameMap(eq(media), argThat(list ->
                        list.size() == 1 && list.getFirst().getName().equals("ep1.mkv")));
            }
        }
    }

    @Nested
    @DisplayName("addAllTorrents() - Add Torrents and Set Hash")
    class AddAllTorrentsTests {

        @Test
        @DisplayName("7.1 single media sets hash and future")
        void addAllTorrents_singleMedia_setsHashAndFuture() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
                media.setTorrentPath(Path.of("test.torrent"));

                setupAddTorrentMocks(mockedDecoder, media, "expectedHash");

                List<MediaDto> result = qBitService.addAllTorrents(List.of(media));

                assertEquals(1, result.size());
                assertEquals("expectedHash", result.getFirst().getTorrentHash());
                assertNotNull(result.getFirst().getFuture());
            }
        }

        @Test
        @DisplayName("7.2 multiple media all processed")
        void addAllTorrents_multipleMedia_allProcessed() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media1 = createMediaDto("Media1", CategoryType.SERIES, 1);
                media1.setTorrentPath(Path.of("test1.torrent"));
                MediaDto media2 = createMediaDto("Media2", CategoryType.MOVIES, 0);
                media2.setTorrentPath(Path.of("test2.torrent"));
                MediaDto media3 = createMediaDto("Media3", CategoryType.SERIES, 2);
                media3.setTorrentPath(Path.of("test3.torrent"));

                setupAddTorrentMocks(mockedDecoder, media1, "hash1");
                setupAddTorrentMocks(mockedDecoder, media2, "hash2");
                setupAddTorrentMocks(mockedDecoder, media3, "hash3");

                List<MediaDto> result = qBitService.addAllTorrents(List.of(media1, media2, media3));

                assertEquals(3, result.size());
                result.forEach(m -> {
                    assertNotNull(m.getTorrentHash());
                    assertNotNull(m.getFuture());
                });
            }
        }

        @Test
        @DisplayName("7.3 calls API addTorrent with correct parameters")
        void addAllTorrents_callsApiAddTorrent() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
                media.setTorrentPath(Path.of("test.torrent"));
                media.setHevc(true);
                media.setHideFromScan(true);

                setupAddTorrentMocks(mockedDecoder, media, "hash1");

                when(mediaNamingService.generateMediaString(media)).thenReturn("/media/path");
                when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

                qBitService.addAllTorrents(List.of(media));

                verify(qBitAPI).addTorrent(
                        eq(Path.of("test.torrent")),
                        eq("/media/path"),
                        eq("TestMedia S01"),
                        eq("TestCategorySeries"),
                        eq(true),
                        eq(true)
                );
            }
        }

        @Test
        @DisplayName("7.4 calls namingService for path generation")
        void addAllTorrents_callsNamingServiceForPaths() {
            try (MockedStatic<TorrentDecoder> mockedDecoder = mockStatic(TorrentDecoder.class)) {
                MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
                media.setTorrentPath(Path.of("test.torrent"));

                setupAddTorrentMocks(mockedDecoder, media, "hash1");

                qBitService.addAllTorrents(List.of(media));

                verify(mediaNamingService).generateMediaString(media);
                verify(mediaNamingService).generateTorrentString(media);
            }
        }
    }

    @Nested
    @DisplayName("continueDownload() - Recheck, Resume, Delete Duplicates")
    class ContinueDownloadTests {

        @Test
        @DisplayName("8.1 no completed torrents - no delete")
        void continueDownload_noCompletedTorrents_completedFuture() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            CompletableFuture<Void> result = qBitService.continueDownload(media);

            result.get(5, TimeUnit.SECONDS);
            verify(qBitAPI).recheckTorrent("testHash");
            verify(qBitAPI).resume("testHash");
            verify(qBitAPI, never()).delete(anyString(), anyBoolean());
        }

        @Test
        @DisplayName("8.2 matching torrent in DOWNLOADING state - no delete")
        void continueDownload_matchingTorrentDownloading_noDelete() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            Torrent existingTorrent = new Torrent("TestMedia S01", "/path", "oldHash", "TestCategorySeries", 1, TorrentState.DOWNLOADING);
            completedTorrents.put("TestCategorySeries", CompletableFuture.completedFuture(List.of(existingTorrent)));

            CompletableFuture<Void> result = qBitService.continueDownload(media);

            result.get(5, TimeUnit.SECONDS);
            verify(qBitAPI, never()).delete(anyString(), anyBoolean());
        }

        @Test
        @DisplayName("8.3 matching torrent in CHECKING_RESUME_DATA - no delete")
        void continueDownload_matchingTorrentCheckingResumeData_noDelete() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            Torrent existingTorrent = new Torrent("TestMedia S01", "/path", "oldHash", "TestCategorySeries", 1, TorrentState.CHECKING_RESUME_DATA);
            completedTorrents.put("TestCategorySeries", CompletableFuture.completedFuture(List.of(existingTorrent)));

            CompletableFuture<Void> result = qBitService.continueDownload(media);

            result.get(5, TimeUnit.SECONDS);
            verify(qBitAPI, never()).delete(anyString(), anyBoolean());
        }

        @Test
        @DisplayName("8.4 matching torrent in CHECKING_DL - no delete")
        void continueDownload_matchingTorrentCheckingDl_noDelete() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            Torrent existingTorrent = new Torrent("TestMedia S01", "/path", "oldHash", "TestCategorySeries", 1, TorrentState.CHECKING_DL);
            completedTorrents.put("TestCategorySeries", CompletableFuture.completedFuture(List.of(existingTorrent)));

            CompletableFuture<Void> result = qBitService.continueDownload(media);

            result.get(5, TimeUnit.SECONDS);
            verify(qBitAPI, never()).delete(anyString(), anyBoolean());
        }

        @Test
        @DisplayName("8.5 matching torrent in PAUSED_UP - deletes old torrent")
        void continueDownload_matchingTorrentPausedUp_deletesOld() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.delete("oldHash", false)).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            Torrent existingTorrent = new Torrent("TestMedia S01", "/path", "oldHash", "TestCategorySeries", 1, TorrentState.PAUSED_UP);
            completedTorrents.put("TestCategorySeries", CompletableFuture.completedFuture(List.of(existingTorrent)));

            CompletableFuture<Void> result = qBitService.continueDownload(media);

            result.get(5, TimeUnit.SECONDS);
            verify(qBitAPI).delete("oldHash", false);
        }

        @Test
        @DisplayName("8.6 matching torrent in UPLOADING - deletes old torrent")
        void continueDownload_matchingTorrentUploading_deletesOld() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.delete("oldHash", false)).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            Torrent existingTorrent = new Torrent("TestMedia S01", "/path", "oldHash", "TestCategorySeries", 1, TorrentState.UPLOADING);
            completedTorrents.put("TestCategorySeries", CompletableFuture.completedFuture(List.of(existingTorrent)));

            CompletableFuture<Void> result = qBitService.continueDownload(media);

            result.get(5, TimeUnit.SECONDS);
            verify(qBitAPI).delete("oldHash", false);
        }

        @Test
        @DisplayName("8.7 no matching name - no delete")
        void continueDownload_noMatchingName_noDelete() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            Torrent existingTorrent = new Torrent("DifferentName", "/path", "oldHash", "TestCategorySeries", 1, TorrentState.PAUSED_UP);
            completedTorrents.put("TestCategorySeries", CompletableFuture.completedFuture(List.of(existingTorrent)));

            CompletableFuture<Void> result = qBitService.continueDownload(media);

            result.get(5, TimeUnit.SECONDS);
            verify(qBitAPI, never()).delete(anyString(), anyBoolean());
        }

        @Test
        @DisplayName("8.8 recheck and resume always called")
        void continueDownload_recheckAndResumeAlwaysCalled() throws Exception {
            MediaDto media = createMediaDto("TestMedia", CategoryType.SERIES, 1);
            media.setTorrentHash("testHash");

            HttpResponse<String> response = createHttpResponse(200, "");
            when(qBitAPI.recheckTorrent("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(qBitAPI.resume("testHash")).thenReturn(CompletableFuture.completedFuture(response));
            when(mediaNamingService.generateTorrentString(media)).thenReturn("TestMedia S01");

            qBitService.continueDownload(media).get(5, TimeUnit.SECONDS);

            verify(qBitAPI).recheckTorrent("testHash");
            verify(qBitAPI).resume("testHash");
        }
    }

    @Nested
    @DisplayName("addAndProcessTorrents() - Full Orchestration")
    class AddAndProcessTorrentsTests {

        // Use real torrent file since MockedStatic doesn't propagate to ForkJoinPool threads
        private final Path testTorrentPath = Path.of("src", "test", "resources", "torrents", "TestFile1.torrent");

        private MediaDto createMediaWithRealTorrent(String name, int season) {
            MediaDto media = createMediaDto(name, CategoryType.SERIES, season);
            media.setTorrentPath(testTorrentPath);
            return media;
        }

        private void setupProcessingApiMocks(int addStatusCode, String addBody) {
            HttpResponse<String> addResponse = createHttpResponse(addStatusCode, addBody);
            when(qBitAPI.addTorrent(any(Path.class), anyString(), anyString(), anyString(), anyBoolean(), anyBoolean()))
                    .thenReturn(CompletableFuture.completedFuture(addResponse));

            HttpResponse<String> okResponse = createHttpResponse(200, "");
            // recheck/resume may not be called if the add fails, so use lenient
            lenient().when(qBitAPI.recheckTorrent(anyString())).thenReturn(CompletableFuture.completedFuture(okResponse));
            lenient().when(qBitAPI.resume(anyString())).thenReturn(CompletableFuture.completedFuture(okResponse));

            when(mediaNamingService.generateMediaString(any())).thenReturn("/media/path");
            when(mediaNamingService.generateTorrentString(any())).thenReturn("TestMedia S01");
            // generateRenameMap is called in whenComplete which runs regardless of success/failure
            lenient().when(mediaNamingService.generateRenameMap(any(), anyList())).thenReturn(Map.of());
        }

        @Test
        @DisplayName("10.1 happy path - saves media")
        void addAndProcessTorrents_happyPath_savesMedia() throws Exception {
            MediaDto media = createMediaWithRealTorrent("TestMedia", 1);
            setupProcessingApiMocks(200, "Ok.");
            completedTorrents.put(media.getCategory().getName(), CompletableFuture.completedFuture(Collections.emptyList()));

            qBitService.addAndProcessTorrents(List.of(media));

            verify(mediaService).saveMedia(media);
        }

        @Test
        @DisplayName("10.2 add fails with Fails. body - media NOT saved")
        void addAndProcessTorrents_addFails_mediaNotSaved() throws Exception {
            MediaDto media = createMediaWithRealTorrent("TestMedia", 1);
            setupProcessingApiMocks(200, "Fails.");
            completedTorrents.put(media.getCategory().getName(), CompletableFuture.completedFuture(Collections.emptyList()));

            qBitService.addAndProcessTorrents(List.of(media));

            // The add response body is "Fails." which indicates failure.
            // Media should NOT be saved when the torrent add operation fails.
            verify(mediaService, never()).saveMedia(media);
        }

        @Test
        @DisplayName("10.3 add returns non-200 - media NOT saved")
        void addAndProcessTorrents_addNon200_mediaNotSaved() throws Exception {
            MediaDto media = createMediaWithRealTorrent("TestMedia", 1);
            setupProcessingApiMocks(500, "Error");
            completedTorrents.put(media.getCategory().getName(), CompletableFuture.completedFuture(Collections.emptyList()));

            qBitService.addAndProcessTorrents(List.of(media));

            // HTTP 500 indicates the add operation failed.
            // Media should NOT be saved when the torrent add operation fails.
            verify(mediaService, never()).saveMedia(media);
        }

        @Test
        @DisplayName("10.5 multiple media all succeed - saveMedia called for each")
        void addAndProcessTorrents_multipleMediaAllSucceed() throws Exception {
            MediaDto media1 = createMediaWithRealTorrent("Media1", 1);
            MediaDto media2 = createMediaWithRealTorrent("Media2", 1);
            MediaDto media3 = createMediaWithRealTorrent("Media3", 1);

            setupProcessingApiMocks(200, "Ok.");
            completedTorrents.put("TestCategorySeries", CompletableFuture.completedFuture(Collections.emptyList()));

            qBitService.addAndProcessTorrents(List.of(media1, media2, media3));

            verify(mediaService).saveMedia(media1);
            verify(mediaService).saveMedia(media2);
            verify(mediaService).saveMedia(media3);
        }

        @Test
        @DisplayName("10.9 happy path with real torrent - media saved")
        void addAndProcessTorrents_realTorrent_mediaSaved() throws Exception {
            MediaDto media = createMediaWithRealTorrent("TestMedia", 1);
            setupProcessingApiMocks(200, "Ok.");
            completedTorrents.put(media.getCategory().getName(), CompletableFuture.completedFuture(Collections.emptyList()));

            qBitService.addAndProcessTorrents(List.of(media));

            // Verify the torrent hash was set from the real torrent file
            assertNotNull(media.getTorrentHash());
            assertNotNull(media.getFuture());
            verify(mediaService).saveMedia(media);
        }

        @Test
        @DisplayName("10.10 makeRenameMaps called - generateRenameMap invoked")
        void addAndProcessTorrents_makeRenameMapsCalled() throws Exception {
            MediaDto media = createMediaWithRealTorrent("TestMedia", 1);
            setupProcessingApiMocks(200, "Ok.");
            completedTorrents.put(media.getCategory().getName(), CompletableFuture.completedFuture(Collections.emptyList()));

            qBitService.addAndProcessTorrents(List.of(media));

            // makeRenameMaps is called in whenComplete, which runs regardless of success/failure
            verify(mediaNamingService).generateRenameMap(any(), anyList());
        }
    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    private UserSettings createUserSettings() {
        UserSettings settings = new UserSettings();
        settings.setHost("localhost");
        settings.setPort(8080);
        settings.setLogin("admin");
        settings.setHashPassword(Base64.getEncoder().encodeToString("password".getBytes()));
        return settings;
    }

    private MediaDto createMediaDto(String name, CategoryType categoryType, int season) {
        MediaDto media = new MediaDto();
        media.setName(name);
        media.addSeason(new MediaSeason(season, new ArrayList<>(), false));
        media.setPreviousSeriesCount(0);
        media.setPath("/media/path");

        Category category = new Category();
        category.setCategoryType(categoryType);
        if (categoryType == CategoryType.SERIES) {
            category.setName("TestCategorySeries");
        } else {
            category.setName("TestCategoryMovies");
        }
        media.setCategory(category);
        return media;
    }

    private TorrentContentFile createTorrentContentFile(String name, FilePriority priority, int index) {
        TorrentContentFile file = new TorrentContentFile();
        file.setName(name);
        file.setPriority(priority);
        file.setIndex(index);
        file.setProgress(0.0f);
        return file;
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> createHttpResponse(int statusCode, String body) {
        HttpResponse<String> response = mock(HttpResponse.class, withSettings().lenient());
        lenient().when(response.statusCode()).thenReturn(statusCode);
        lenient().when(response.body()).thenReturn(body);
        return response;
    }

    private void setupAddTorrentMocks(MockedStatic<TorrentDecoder> mockedDecoder, MediaDto media, String hash) {
        mockedDecoder.when(() -> TorrentDecoder.loadDictionary(any())).thenReturn(new HashMap<>());
        mockedDecoder.when(() -> TorrentDecoder.getTorrentHash(any())).thenReturn(hash);

        HttpResponse<String> addResponse = createHttpResponse(200, "Ok.");
        lenient().when(qBitAPI.addTorrent(any(Path.class), anyString(), anyString(), anyString(), anyBoolean(), anyBoolean()))
                .thenReturn(CompletableFuture.completedFuture(addResponse));

        lenient().when(mediaNamingService.generateMediaString(any())).thenReturn("/media/path");
        lenient().when(mediaNamingService.generateTorrentString(any())).thenReturn("TestName S01");
    }

}
