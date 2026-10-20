package com.planetrealms.commons.logger;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiPredicate;

/** A filter over (level, sourceId), evaluated for every event. */
@RequiredArgsConstructor
public final class FilteredLogSink implements LogSink {
    private final @NotNull LogSink delegate;
    private final @NotNull BiPredicate<DebugLevel, String> enabled;

    @Override
    public void log(
        @NotNull DebugLevel level,
        @NotNull String sourceId,
        @NotNull String message,
        @Nullable Throwable throwable
    ) {
        if (enabled.test(level, sourceId))
            delegate.log(level, sourceId, message, throwable);
    }
}
