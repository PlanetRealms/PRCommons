package com.planetrealms.commons.utils;

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

@UtilityClass
public class PastesDevUtil {

    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();
    private static final String API_URL = "https://api.pastes.dev/post";

    /**
     * Uploads content to pastes.dev asynchronously.
     *
     * @param content
     *            The text content to upload.
     * @param contentType
     *            The MIME type (e.g. "text/plain", "text/yaml").
     * @return A CompletableFuture resolving to the full paste URL
     * @implNote Make sure to handle
     *           {@link CompletableFuture#exceptionally(Function)} on the returned
     *           value to catch any upload errors and log them
     */
    public static @NotNull CompletableFuture<@NotNull String> uploadAsync(@NotNull String content,
            @NotNull String contentType) {
        final HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(content, StandardCharsets.UTF_8))
                .build();

        return HTTP_CLIENT
                .sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 201)
                        throw new RuntimeException("pastes.dev upload failed with status: " + response.statusCode());

                    // Response body: {"key":"xxxxxxxxxx"}
                    final String body = response.body();
                    final String key = body
                            .replace("{", "")
                            .replace("}", "")
                            .replace("\"key\":", "")
                            .replace("\"", "")
                            .trim();
                    return "https://pastes.dev/" + key;
                });
    }

    /**
     * Fetches raw content from a pastes.dev URL asynchronously.
     *
     * @param url
     *            The full pastes.dev URL (e.g. https://pastes.dev/abc123).
     * @return A CompletableFuture resolving to the raw paste content.
     */
    public static @NotNull CompletableFuture<@NotNull String> fetchAsync(String url) {
        // pastes.dev raw content is served at /raw/{key}
        final String rawUrl = url.replace("https://pastes.dev/", "https://api.pastes.dev/");
        final HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(rawUrl))
                .GET()
                .build();

        return HTTP_CLIENT
                .sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200)
                        throw new RuntimeException("pastes.dev fetch failed with status: " + response.statusCode());
                    return response.body();
                });
    }
}
