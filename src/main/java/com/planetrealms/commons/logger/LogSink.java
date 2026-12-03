package com.planetrealms.commons.logger;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Unchanged existing API. */
public interface LogSink {
    void log(
        @NotNull DebugLevel level,
        @NotNull String sourceId,
        @NotNull String message,
        @Nullable Throwable throwable
    );
}
