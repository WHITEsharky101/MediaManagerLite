package ru.whitesharky.mediamanagerlite.adapter.api;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.core5.http.NameValuePair;
import org.apache.hc.core5.net.URIBuilder;

import java.io.IOException;
import java.net.*;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;


@Slf4j
public abstract class API {
    private final String baseUrl;
    private final String basePath;
    @Getter
    private volatile HttpClient httpClient;
    private final ProxySelector proxySelector;
    private final CookieManager cookieManager;

    protected API(String scheme, String host, int port, String basePath) {
        this(scheme, host, port, basePath, ProxySelector.getDefault());
    }

    protected API(String scheme, String host, int port, String basePath, ProxySelector proxySelector) {
        this.baseUrl = buildBaseUrl(scheme, host, port);
        this.basePath = basePath;
        this.proxySelector = proxySelector;
        this.cookieManager = new CookieManager();
        this.httpClient = createHttpClient();
    }

    private String buildBaseUrl(String scheme, String host, int port) {
        return scheme + "://" + host + ":" + port;
    }

    private HttpClient createHttpClient() {
        return HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .proxy(proxySelector)
                .version(HttpClient.Version.HTTP_2)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(15))
                .executor(Executors.newFixedThreadPool(20))
                .build();
    }

    protected URI buildUri(String endpoint) {
        return buildUri(endpoint, Collections.emptyList());
    }

    protected URI buildUri(String endpoint, List<NameValuePair> parameters) {
        try {
            return new URIBuilder(baseUrl)
                    .setPath(basePath + endpoint)
                    .addParameters(parameters)
                    .build();
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Invalid URI parameters", ex);
        }
    }

    protected HttpRequest.Builder requestBuilder(URI uri) {
        return HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(15));
    }

    protected HttpRequest buildGetRequest(String endpoint) {
        return requestBuilder(buildUri(endpoint)).GET().build();
    }

    protected HttpRequest buildGetRequest(String endpoint, List<NameValuePair> parameters) {
        return requestBuilder(buildUri(endpoint, parameters)).GET().build();
    }

    protected HttpRequest buildPostRequest(String endpoint, Map<String, String> formData) {
        return requestBuilder(buildUri(endpoint))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(ofFormData(formData))
                .build();
    }

    private HttpRequest.BodyPublisher ofFormData(Map<String, String> data) {
        String formString = data.entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        return HttpRequest.BodyPublishers.ofString(formString);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    protected HttpResponse<String> sendRequest(HttpRequest request) throws ApiException {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            log.error("Request interrupted", ie);
            throw new ApiException("Request interrupted", ie);
        } catch (IOException ioe) {
            log.error("IO error while sending request", ioe);
            throw new ApiException("IO error while sending request", ioe);
        }
    }

    protected CompletableFuture<HttpResponse<String>> sendAsyncRequest(HttpRequest request) {
        return sendAsyncRequest(request, Collections.emptySet());
    }

    protected CompletableFuture<HttpResponse<String>> sendAsyncRequest(HttpRequest request, Set<Integer> retryOnStatuses) {
        return retryAsync(
                () -> httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                        .thenCompose(response -> {
                            int status = response.statusCode();
                            if (retryOnStatuses != null && retryOnStatuses.contains(status)) {
                                return CompletableFuture.<HttpResponse<String>>failedFuture(
                                        new IOException("Transient HTTP status: " + status + ", body: " + response.body())
                                );
                            }
                            if (status == 429 || (status >= 500 && status <= 599)) {
                                return CompletableFuture.failedFuture(
                                        new IOException("Transient HTTP status: " + status + ", body: " + response.body())
                                );
                            }
                            if (status == 200 && "Fails.".equals(response.body())) {
                                return CompletableFuture.<HttpResponse<String>>failedFuture(
                                        new IOException("Transient API error. Body=" + response.body()));
                            }
                            if (status == 409) {
                                return CompletableFuture.failedFuture(
                                        new NonRetryableException("Non-retryable HTTP 409. Body=" + response.body())
                                );
                            }
                            return CompletableFuture.completedFuture(response);
                        }),
                4, Duration.ofSeconds(1), 1
        );
    }

    private <T> CompletableFuture<T> retryAsync(
            Supplier<CompletableFuture<T>> action,
            int maxAttempts,
            Duration delay,
            int attempt
    ) {
        return action.get().handle((result, ex) -> {
            if (ex == null) {
                return CompletableFuture.completedFuture(result);
            }

            Throwable cause = ex instanceof CompletionException && ex.getCause() != null ? ex.getCause() : ex;

            if (cause instanceof NonRetryableException) {
                log.error("Non-retryable error on attempt {}/{}: {}", attempt, maxAttempts, cause.getMessage());
                return CompletableFuture.<T>failedFuture(cause);
            }

            if (attempt >= maxAttempts) {
                log.error("Final attempt {}/{} failed: {}", attempt, maxAttempts, cause.getMessage(), cause);
                return CompletableFuture.<T>failedFuture(cause);
            }

            long backoffMillis = delay.toMillis() * (1L << (attempt - 1));
            long jitter = ThreadLocalRandom.current().nextLong(backoffMillis / 2);
            backoffMillis = backoffMillis / 2 + jitter;

            log.warn("Attempt {}/{} failed with {}: {}. Retrying after {} ms",
                    attempt, maxAttempts, cause.getClass().getSimpleName(), cause.getMessage(), backoffMillis);

            return CompletableFuture.supplyAsync(
                    () -> null,
                    CompletableFuture.delayedExecutor(backoffMillis, TimeUnit.MILLISECONDS)
            ).thenCompose(ignored -> retryAsync(action, maxAttempts, delay, attempt + 1));
        }).thenCompose(Function.identity());
    }


    public void setProxy(ProxySelector proxySelector) {
        this.httpClient = createHttpClient();
    }

    public void clearProxy() {
        this.httpClient = HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .proxy(ProxySelector.getDefault())
                .build();
    }
}
