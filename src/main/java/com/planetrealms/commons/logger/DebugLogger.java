package com.planetrealms.commons.logger;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class DebugLogger {
    private final @NotNull LogSink sink;
    private final boolean forwardsSuppressed;
    private final @NotNull String pluginName;
    @Getter
    @Setter
    private volatile @NotNull DebugLevel minLevel = DebugLevel.INFO;
    private final @NotNull Map<String, DebugLevel> sourceLevels = new ConcurrentHashMap<>();

    /** Existing behavior: levels below the configured minimum are discarded. */
    public DebugLogger(@NotNull LogSink sink, @NotNull String pluginName) {
        this.sink = Objects.requireNonNull(sink, "sink");
        this.pluginName = Objects.requireNonNull(pluginName, "pluginName");
        this.forwardsSuppressed = false;
    }

    /**
     * Console-enabled events go to consoleSink; events hidden from the console
     * go to suppressedSink (normally Loki). A log event is sent to exactly one.
     */
    public DebugLogger(
        @NotNull LogSink consoleSink,
        @NotNull LogSink suppressedSink,
        @NotNull String pluginName
    ) {
        Objects.requireNonNull(consoleSink, "consoleSink");
        Objects.requireNonNull(suppressedSink, "suppressedSink");
        this.pluginName = Objects.requireNonNull(pluginName, "pluginName");
        this.forwardsSuppressed = true;
        this.sink = new CompositeLogSink(
            new FilteredLogSink(consoleSink, this::isConsoleEnabled),
            new FilteredLogSink(suppressedSink, (level, sourceId) -> !isConsoleEnabled(level, sourceId))
        );
    }

    public void setSourceLevel(@NotNull DebugSource source, @Nullable DebugLevel level) {
        if (level == null)
            sourceLevels.remove(source.name());
        else
            sourceLevels.put(source.name(), level);
    }

    /** Whether the source/level is enabled for the *console* output. */
    public boolean isSourceEnabled(@NotNull DebugSource source, @NotNull DebugLevel level) {
        return isConsoleEnabled(level, source.name());
    }

    private boolean isConsoleEnabled(@NotNull DebugLevel level, @NotNull String sourceId) {
        DebugLevel threshold = sourceLevels.getOrDefault(sourceId, minLevel);
        return level.isEnabled(threshold);
    }

    public void resetSourceLevels() {
        sourceLevels.clear();
    }

    private void log(
        @NotNull DebugLevel level,
        @NotNull DebugSource source,
        @NotNull String msg,
        @Nullable Throwable throwable
    ) {
        final String sourceId = source.name();
        if (!forwardsSuppressed && !isConsoleEnabled(level, sourceId))
            return;

        final String caller = detectCallerSource();
        final String formatted = pluginName + "/" + level.name() + ":" + sourceId + ":" + caller;
        sink.log(level, sourceId, formatted + ": " + msg, throwable);
    }

    /** "Class#method" auto-detection, preserved from the existing logger. */
    private static @Nullable String detectCallerSource() {
        try {
            final StackTraceElement[] stack = Thread.currentThread().getStackTrace();
            for (int i = 4; i < stack.length; i++) {
                final StackTraceElement element = stack[i];
                final String className = element.getClassName();
                final String methodName = element.getMethodName();
                if (isValidCaller(className, methodName)) {
                    final String shortClass = shortClassName(className);
                    return methodName.equals("<init>") ? shortClass : shortClass + "#" + methodName;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean isValidCaller(@NotNull String className, @NotNull String methodName) {
        return !className.startsWith("java.") &&
            !className.startsWith("sun.") &&
            !className.contains("$Lambda$") &&
            !methodName.equals("lambda$") &&
            !methodName.startsWith("access$");
    }

    private static @NotNull String shortClassName(@NotNull String fullClassName) {
        final int dollarIndex = fullClassName.indexOf('$');
        if (dollarIndex > 0)
            fullClassName = fullClassName.substring(0, dollarIndex);
        final int lastDot = fullClassName.lastIndexOf('.');
        return lastDot > 0 ? fullClassName.substring(lastDot + 1) : fullClassName;
    }

    public void trace(@NotNull DebugSource source, @NotNull String msg) {
        log(DebugLevel.TRACE, source, msg, null);
    }

    public void debug(@NotNull DebugSource source, @NotNull String msg) {
        log(DebugLevel.DEBUG, source, msg, null);
    }

    public void info(@NotNull DebugSource source, @NotNull String msg) {
        log(DebugLevel.INFO, source, msg, null);
    }

    public void warn(@NotNull DebugSource source, @NotNull String msg) {
        log(DebugLevel.WARN, source, msg, null);
    }

    public void error(@NotNull DebugSource source, @NotNull String msg) {
        log(DebugLevel.ERROR, source, msg, null);
    }

    public void error(@NotNull Collection<@NotNull DebugSource> sources, @NotNull String msg) {
        for (DebugSource source : sources)
            log(DebugLevel.ERROR, source, msg, null);
    }

    public void error(@NotNull DebugSource source, @NotNull String msg, @Nullable Throwable throwable) {
        log(DebugLevel.ERROR, source, msg, throwable);
    }

    public void error(
        @NotNull Collection<@NotNull DebugSource> sources,
        @NotNull String msg,
        @Nullable Throwable throwable
    ) {
        for (DebugSource source : sources)
            log(DebugLevel.ERROR, source, msg, throwable);
    }

    public void debug(@NotNull DebugSource source, @NotNull Supplier<@NotNull String> msgSupplier) {
        if (forwardsSuppressed || isSourceEnabled(source, DebugLevel.DEBUG))
            log(DebugLevel.DEBUG, source, msgSupplier.get(), null);
    }

    public void trace(@NotNull DebugSource source, @NotNull Supplier<@NotNull String> msgSupplier) {
        if (forwardsSuppressed || isSourceEnabled(source, DebugLevel.TRACE))
            log(DebugLevel.TRACE, source, msgSupplier.get(), null);
    }

    public @NotNull String getActiveSources() {
        return sourceLevels.entrySet().stream()
            .map(e -> e.getKey() + "=" + e.getValue().name())
            .sorted()
            .collect(Collectors.joining(", "));
    }
}
