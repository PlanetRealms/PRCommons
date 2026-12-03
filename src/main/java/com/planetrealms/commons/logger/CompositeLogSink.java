package com.planetrealms.commons.logger;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class CompositeLogSink implements LogSink {
    private final @NotNull List<LogSink> sinks;

    public CompositeLogSink(@NotNull LogSink... sinks) {
        this.sinks = List.of(sinks);
    }

    @Override
    public void log(
        @NotNull DebugLevel level,
        @NotNull String sourceId,
        @NotNull String message,
        @Nullable Throwable throwable
    ) {
        for (LogSink sink : sinks)
            sink.log(level, sourceId, message, throwable);
    }
}
