package com.planetrealms.commons.logger;

import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class DebugLogger {
    private final @NotNull LogSink sink;
    @Setter
    private volatile @NotNull DebugLevel minLevel = DebugLevel.INFO;
    private final @NotNull String pluginName;

    private final @NotNull Map<@NotNull String, @NotNull DebugLevel> sourceLevels = new ConcurrentHashMap<>();

    public void setSourceLevel(@NotNull DebugSource source, @Nullable DebugLevel level) {
        if (level == null)
            sourceLevels.remove(source.name());
        else
            sourceLevels.put(source.name(), level);
    }

    public boolean isSourceEnabled(@NotNull DebugSource source, @NotNull DebugLevel level) {
        final DebugLevel effectiveLevel = sourceLevels.getOrDefault(source.name(), minLevel);
        return level.isEnabled(effectiveLevel);
    }

    public void resetSourceLevels() {
        sourceLevels.clear();
    }

    private void log(@NotNull DebugLevel level, @NotNull DebugSource source, @NotNull String msg,
            @Nullable Throwable t) {
        if (!this.isSourceEnabled(source, level))
            return;

        final String caller = detectCallerSource();
        final String formatted = String.format(
                "%s/%s:%s:%s",
                pluginName, level.name(), source.name(), caller);

        sink.log(level, source.name(), formatted + ": " + msg, t);
    }

    /**
     * "Class#method" auto-detection
     */
    private static @Nullable String detectCallerSource() {
        try {
            final StackTraceElement[] stack = Thread.currentThread()
                    .getStackTrace();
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

        return lastDot > 0
                ? fullClassName.substring(lastDot + 1)
                : fullClassName;
    }

    public void trace(@NotNull DebugSource source, @NotNull String msg) {
        this.log(DebugLevel.TRACE, source, msg, null);
    }

    public void debug(@NotNull DebugSource source, @NotNull String msg) {
        this.log(DebugLevel.DEBUG, source, msg, null);
    }

    public void info(@NotNull DebugSource source, @NotNull String msg) {
        this.log(DebugLevel.INFO, source, msg, null);
    }

    public void warn(@NotNull DebugSource source, @NotNull String msg) {
        this.log(DebugLevel.WARN, source, msg, null);
    }

    public void error(@NotNull DebugSource source, @NotNull String msg) {
        this.log(DebugLevel.ERROR, source, msg, null);
    }

    public void error(@NotNull Collection<@NotNull DebugSource> sources, @NotNull String msg) {
        for (DebugSource source : sources) {
            this.log(DebugLevel.ERROR, source, msg, null);
        }
    }

    public void error(@NotNull DebugSource source, @NotNull String msg, @Nullable Throwable t) {
        this.log(DebugLevel.ERROR, source, msg, t);
    }

    public void error(@NotNull Collection<@NotNull DebugSource> sources, @NotNull String msg, @Nullable Throwable t) {
        for (DebugSource source : sources) {
            this.log(DebugLevel.ERROR, source, msg, t);
        }
    }

    // Lazy evaluation
    public void debug(@NotNull DebugSource source, @NotNull Supplier<@NotNull String> msgSupplier) {
        if (this.isSourceEnabled(source, DebugLevel.DEBUG))
            log(DebugLevel.DEBUG, source, msgSupplier.get(), null);
    }

    public @NotNull String getActiveSources() {
        return sourceLevels.entrySet()
                .stream()
                .map(e -> e.getKey() + "=" + e.getValue()
                        .name())
                .sorted()
                .collect(Collectors.joining(", "));
    }
}
