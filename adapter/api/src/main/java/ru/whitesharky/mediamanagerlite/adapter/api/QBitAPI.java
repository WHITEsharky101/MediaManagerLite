package ru.whitesharky.mediamanagerlite.adapter.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.core5.http.NameValuePair;
import org.apache.hc.core5.http.message.BasicNameValuePair;
import ru.whitesharky.mediamanagerlite.domain.UserSettings;

import java.net.*;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Slf4j
public class QBitAPI extends API {
    private static final String SCHEME = "http";
    private static final String API_PATH = "/api/v2/";
    private static final String SID_COOKIE_NAME = "sid";


    private final String username;
    private final byte[] password;
    private final URI baseUri;
    private volatile Instant sessionExpiry;
    private volatile int sessionTimeout;

    public QBitAPI(UserSettings userSettings) {
        super(SCHEME,
                userSettings.getHost(),
                userSettings.getPort(),
                API_PATH);
        this.username = userSettings.getLogin();
        this.password = Base64.getDecoder().decode(userSettings.getHashPassword());
        this.baseUri = buildUri("");
    }

    private void login() {
        clearSessionCookies();

        Map<String, String> formData = new HashMap<>();
        formData.put("username", username);
        formData.put("password", new String(password));

        try {
            HttpRequest request = buildPostRequest("auth/login", formData);
            HttpResponse<String> response = sendRequest(request);

            if (response.statusCode() != 200 && response.statusCode() != 204) {
                throw new QBitApiException(response.statusCode(), "Login failed", response.body());
            }
            extractAndStoreSessionCookie(response);
            fetchSessionTimeout();
        } catch (ApiException ex) {
            log.error("Login failed", ex);
            throw new QBitApiException(500, "Login failed", ex);
        }
    }

    private void clearSessionCookies() {
        getCookieStore().removeAll();
    }

    private void extractAndStoreSessionCookie(HttpResponse<String> response) {
        Optional<String> cookieHeader = response.headers().firstValue("Set-Cookie");

        if (cookieHeader.isEmpty()) {
            log.error("QBit cookieHeader empty");
            throw new QBitApiException(500, "Session cookie not found in response");
        }

        List<HttpCookie> cookies = HttpCookie.parse(cookieHeader.get());
        HttpCookie sidCookie = cookies.stream()
                .filter(c -> c.getName().toLowerCase().contains(SID_COOKIE_NAME))
                .findFirst()
                .orElseThrow(() -> new QBitApiException(500, "SID cookie not found in response"));

        sidCookie.setPath("/");
        sidCookie.setVersion(0);
        getCookieStore().add(baseUri, sidCookie);
    }

    private CookieStore getCookieStore() {
        return ((CookieManager) getHttpClient().cookieHandler().orElseThrow()).getCookieStore();
    }

    private void fetchSessionTimeout() {
        try {
            HttpRequest request = buildGetRequest("app/preferences");
            HttpResponse<String> response = sendRequest(request);
            if (response.statusCode() != 200) {
                log.error("Failed to fetch session timeout {}", response.body());
                throw new QBitApiException(response.statusCode(), "Failed to fetch session timeout", response.body());
            }
            JsonNode json = new ObjectMapper().readTree(response.body());
            this.sessionTimeout = json.get("web_ui_session_timeout").asInt();
            updateSessionExpiration();
        } catch (JsonProcessingException | ApiException ex) {
            log.error("Failed to fetch session timeout");
            throw new QBitApiException(500, "Failed to fetch session timeout", ex);
        }
    }

    private synchronized void ensureSessionActive() {
    if (!isSessionActive()) {
            login();
        }
    }

    private boolean isSessionActive() {
        return sessionExpiry != null && Instant.now().isBefore(sessionExpiry);
    }

    private void updateSessionExpiration() {
        this.sessionExpiry = Instant.now().plusSeconds(sessionTimeout - 10);
    }

    public CompletableFuture<HttpResponse<String>> getTorrentList(Map<String, String> parameters) {
        ensureSessionActive();
        List<NameValuePair> params = convertMapToParams(parameters);
        HttpRequest request = buildGetRequest("torrents/info", params);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> getTorrentList() {
        return getTorrentList(Collections.emptyMap());
    }

    public HttpResponse<String> getTorrentContent(String hash) {
        ensureSessionActive();
        List<NameValuePair> params = List.of(new BasicNameValuePair("hash", hash));
        HttpRequest request = buildGetRequest("torrents/files", params);
        return sendRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> renameTorrentFile(
            String hash, String oldPath, String newPath
    ) {
        ensureSessionActive();
        Map<String, String> formData = Map.of(
                "hash", hash,
                "oldPath", oldPath,
                "newPath", newPath
        );
        HttpRequest request = buildPostRequest("torrents/renameFile", formData);
        log.info("Renaming request: '{}' -> '{}'", oldPath, newPath);
        return sendAsyncRequest(request, Set.of(404));
    }

    public CompletableFuture<HttpResponse<String>> renameFolder(
            String hash, String oldPath, String newPath
    ) {
        ensureSessionActive();
        Map<String, String> formData = Map.of(
                "hash", hash,
                "oldPath", oldPath,
                "newPath", newPath
        );
        HttpRequest request = buildPostRequest("torrents/renameFolder", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> recheckTorrent(Set<String> hashes) {
        ensureSessionActive();
        Map<String, String> formData = Map.of("hashes", String.join("|", hashes));
        HttpRequest request = buildPostRequest("torrents/recheck", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> recheckTorrent(String hash) {
        return recheckTorrent(Set.of(hash));
    }

    public CompletableFuture<HttpResponse<String>> setCategory(Set<String> hashes, String category) {
        ensureSessionActive();
        Map<String, String> formData = Map.of(
                "hashes", String.join("|", hashes),
                "category", category
        );
        HttpRequest request = buildPostRequest("torrents/setCategory", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> setCategory(String hash, String category) {
        return setCategory(Set.of(hash), category);
    }

    public CompletableFuture<HttpResponse<String>> addTorrent(Set<String> urls, Map<String, String> parameters) {
        ensureSessionActive();
        parameters.put("urls", String.join("\n", urls));
        HttpRequest request = buildPostRequest("torrents/add", parameters);
        log.info("Adding request: '{}'", parameters.entrySet());
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> addTorrent(Path url, String savePath, String newName, String category, boolean isHevc, boolean isHideFromScan) {
        Map<String, String> postBody = new HashMap<>();
        var tags = new ArrayList<String>();
        if (isHevc) tags.add("HEVC");
        if (isHideFromScan) tags.add("EXT");
        postBody.put("savepath", savePath);
        postBody.put("category", category);
        postBody.put("rename", newName);
        postBody.put("tags", String.join(", ", tags));
        postBody.put("root_folder", "false");
        postBody.put("skip_checking", "true");
        return addTorrent(Set.of(url.toString()), postBody);
    }

    public CompletableFuture<HttpResponse<String>> resume(Set<String> hashes) {
        ensureSessionActive();
        Map<String, String> formData = Map.of("hashes", String.join("|", hashes));
        HttpRequest request = buildPostRequest("torrents/start", formData);
        log.info("Resume request: '{}'", formData.entrySet());
        return sendAsyncRequest(request, Set.of(404));
    }

    public CompletableFuture<HttpResponse<String>> resume(String hash) {
        return resume(Set.of(hash));
    }

    public CompletableFuture<HttpResponse<String>> pause(Set<String> hashes) {
        ensureSessionActive();
        Map<String, String> formData = Map.of("hashes", String.join("|", hashes));
        HttpRequest request = buildPostRequest("torrents/stop", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> pause(String hash) {
        return pause(Set.of(hash));
    }

    public CompletableFuture<HttpResponse<String>> delete(Set<String> hashes, boolean deleteFiles) {
        ensureSessionActive();
        Map<String, String> formData = Map.of(
                "hashes", String.join("|", hashes),
                "deleteFiles", String.valueOf(deleteFiles)
        );
        HttpRequest request = buildPostRequest("torrents/delete", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> delete(String hash, boolean deleteFiles) {
        return delete(Set.of(hash), deleteFiles);
    }

    public CompletableFuture<HttpResponse<String>> setLocation(Set<String> hashes, String location) {
        ensureSessionActive();
        Map<String, String> formData = Map.of(
                "hashes", String.join("|", hashes),
                "location", location
        );
        HttpRequest request = buildPostRequest("torrents/setLocation", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> setLocation(String hash, String location) {
        return setLocation(Set.of(hash), location);
    }

    public CompletableFuture<HttpResponse<String>> setName(String hash, String name) {
        ensureSessionActive();
        Map<String, String> formData = Map.of(
                "hash", hash,
                "name", name
        );
        HttpRequest request = buildPostRequest("torrents/setName", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> addCategory(String name) {
        ensureSessionActive();
        Map<String, String> formData = Map.of("category", name);
        HttpRequest request = buildPostRequest("torrents/createCategory", formData);
        return sendAsyncRequest(request);
    }

    public CompletableFuture<HttpResponse<String>> setFilePriority(String hash, Set<Integer> ids, int priority) {
        ensureSessionActive();
        String idString = ids.stream().map(String::valueOf).collect(Collectors.joining("|"));
        Map<String, String> formData = Map.of(
                "hash", hash,
                "id", idString,
                "priority", String.valueOf(priority)
        );
        HttpRequest request = buildPostRequest("torrents/filePrio", formData);
        return sendAsyncRequest(request);
    }

    private List<NameValuePair> convertMapToParams(Map<String, String> map) {
        return map.entrySet().stream()
                .map(entry -> new BasicNameValuePair(entry.getKey(), entry.getValue()))
                .collect(Collectors.toList());
    }
}
