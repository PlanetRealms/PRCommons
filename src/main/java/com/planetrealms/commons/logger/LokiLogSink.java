package com.planetrealms.commons.logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;
import java.util.zip.GZIPOutputStream;

/**
 * Nonblocking log producer + one dedicated HTTP worker.
 * <p>
 * Instantiate one sink per plugin, keep it alive for the plugin's lifetime,
 * and close it on disable/shutdown. Endpoint is the full Loki /push URL.
 */
public final class LokiLogSink implements LogSink, AutoCloseable {
    private static final int QUEUE_CAPACITY = 10_000;
    private static final int MAX_BATCH_ENTRIES = 250;
    private static final int MAX_BATCH_BYTES = 512 * 1024;
    private static final long FLUSH_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);
    private static final int MAX_MESSAGE_CHARS = 16_384;
    private static final int MAX_STACK_CHARS = 16_384;
    private static final int MAX_ATTEMPTS = 3;

    private final @NotNull URI endpoint;
    private final @NotNull Map<String, String> labels;
    private final @NotNull Map<String, String> headers;
    private final @NotNull HttpClient client;
    private final @NotNull BlockingQueue<Entry> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final @NotNull AtomicBoolean closed = new AtomicBoolean(false);
    private final @NotNull LongAdder droppedEntries = new LongAdder();
    private final @NotNull LongAdder failedBatches = new LongAdder();
    private final @NotNull Thread worker;

    private long lastNanos;
    private long lastWarningMillis;

    private record Entry(
        long receivedMillis,
        DebugLevel level,
        String sourceId,
        String message,
        @Nullable Throwable throwable
    ) {
    }

    private record EncodedEntry(String timestamp, String line, int bytes) {
    }

    /**
     * Creates a LokiLogSink with the specified endpoint, server, and plugin.
     */
    public LokiLogSink(@NotNull URI endpoint, @NotNull String server, @NotNull String plugin) {
        this(endpoint, Map.of("job", "planetrealms", "server", server, "plugin", plugin), Map.of());
    }

    /**
     * headers can contain Authorization or X-Scope-OrgID when required by Loki.
     * Labels must have Loki-compatible, low-cardinality names and values.
     */
    private LokiLogSink(
        @NotNull URI endpoint,
        @NotNull Map<String, String> labels,
        @NotNull Map<String, String> headers
    ) {
        this.endpoint = endpoint;
        this.labels = Map.copyOf(labels);
        this.headers = Map.copyOf(headers);
        if (labels.isEmpty())
            throw new IllegalArgumentException("Loki requires at least one stream label");
        this.client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
        this.worker = Thread.ofPlatform()
            .name("loki-" + this.labels.getOrDefault("plugin", "logs"))
            .daemon(true)
            .start(this::runWorker);
    }

    /**
     * Runs on a Minecraft/Velocity calling thread: never performs I/O.
     */
    @Override
    public void log(
        @NotNull DebugLevel level,
        @NotNull String sourceId,
        @NotNull String message,
        @Nullable Throwable throwable
    ) {
        if (closed.get() || !queue.offer(new Entry(
            System.currentTimeMillis(), level, sourceId, message, throwable
        ))) {
            droppedEntries.increment();
        }
    }

    public long getDroppedEntries() {
        return droppedEntries.sum();
    }

    public long getFailedBatches() {
        return failedBatches.sum();
    }

    public int getQueuedEntries() {
        return queue.size();
    }

    private void runWorker() {
        EncodedEntry carry = null;
        while (!closed.get() || carry != null || !queue.isEmpty()) {
            if (carry == null) {
                Entry first;
                try {
                    first = queue.poll(1, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    continue;
                }
                if (first == null)
                    continue;
                carry = encode(first);
            }

            JsonArray values = new JsonArray();
            int estimatedBytes = 256;
            long deadline = System.nanoTime() + FLUSH_INTERVAL_NANOS;
            while (carry != null && values.size() < MAX_BATCH_ENTRIES) {
                if (!values.isEmpty() && estimatedBytes + carry.bytes() > MAX_BATCH_BYTES)
                    break;
                JsonArray item = new JsonArray();
                item.add(carry.timestamp());
                item.add(carry.line());
                values.add(item);
                estimatedBytes += carry.bytes();
                carry = null;

                if (values.size() >= MAX_BATCH_ENTRIES)
                    break;
                long waitNanos = Math.max(0, deadline - System.nanoTime());
                if (closed.get())
                    waitNanos = 0;
                try {
                    Entry next = queue.poll(waitNanos, TimeUnit.NANOSECONDS);
                    if (next != null)
                        carry = encode(next);
                } catch (InterruptedException ignored) {
                    // Shutdown is allowed to proceed; accumulated entries still flush.
                }
            }

            if (values.isEmpty())
                continue;

            try {
                byte[] payload = buildRequest(values);
                if (!sendWithRetry(payload)) {
                    failedBatches.increment();
                    droppedEntries.add(values.size());
                }
            } catch (IOException | RuntimeException e) {
                failedBatches.increment();
                droppedEntries.add(values.size());
                warnOccasionally("Cannot encode/send Loki logs: " + e.getClass().getSimpleName());
            }
        }
    }

    private EncodedEntry encode(Entry entry) {
        // Strictly increasing timestamps within this stream, even under concurrent logging.
        lastNanos = Math.max(entry.receivedMillis() * 1_000_000L, lastNanos + 1);
        JsonObject line = new JsonObject();
        line.addProperty("level", entry.level().name());
        line.addProperty("source", entry.sourceId());
        line.addProperty("message", truncate(entry.message(), MAX_MESSAGE_CHARS));
        if (entry.throwable() != null) {
            StringWriter buffer = new StringWriter();
            entry.throwable().printStackTrace(new PrintWriter(buffer));
            line.addProperty("exception", truncate(buffer.toString(), MAX_STACK_CHARS));
        }
        String json = line.toString();
        int estimatedBytes = json.getBytes(StandardCharsets.UTF_8).length + 64;
        return new EncodedEntry(Long.toString(lastNanos), json, estimatedBytes);
    }

    private static String truncate(String value, int maxChars) {
        return value.length() <= maxChars ? value : value.substring(0, maxChars) + "… [truncated]";
    }

    private byte[] buildRequest(JsonArray values) throws IOException {
        JsonObject stream = new JsonObject();
        JsonObject streamLabels = new JsonObject();
        labels.forEach(streamLabels::addProperty);
        stream.add("stream", streamLabels);
        stream.add("values", values);

        JsonArray streams = new JsonArray();
        streams.add(stream);
        JsonObject request = new JsonObject();
        request.add("streams", streams);

        byte[] jsonBytes = request.toString().getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(output)) {
            gzip.write(jsonBytes);
        }
        return output.toByteArray();
    }

    private boolean sendWithRetry(byte[] gzipped) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(5))
            .header("Content-Type", "application/json")
            .header("Content-Encoding", "gzip")
            .POST(HttpRequest.BodyPublishers.ofByteArray(gzipped));
        headers.forEach(builder::header);
        HttpRequest request = builder.build();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
                int status = response.statusCode();
                if (status >= 200 && status < 300)
                    return true;
                if (status != 429 && status < 500) {
                    warnOccasionally("Loki rejected log batch (HTTP " + status + ")");
                    return false; // Most 4xx responses won't be fixed by retrying.
                }
                warnOccasionally("Loki is unavailable (HTTP " + status + ")");
            } catch (IOException e) {
                warnOccasionally("Loki request failed: " + e.getClass().getSimpleName());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                warnOccasionally("Loki HTTP worker interrupted");
                return false;
            }

            if (attempt < MAX_ATTEMPTS) {
                try {
                    Thread.sleep(250L << (attempt - 1));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        return false;
    }

    private void warnOccasionally(String reason) {
        long now = System.currentTimeMillis();
        if (now - lastWarningMillis >= 60_000) {
            lastWarningMillis = now;
            // Avoid routing warnings through the same logger: that could recurse.
            System.err.println("[LokiLogSink] " + reason + "; dropped=" + getDroppedEntries());
        }
    }

    /**
     * Best-effort drain, waiting up to 10 seconds. May drop remaining entries
     * if Loki is unavailable. Never close/re-create this sink per log message.
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true))
            return;
        if (Thread.currentThread() == worker)
            return;
        try {
            worker.join(10_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
