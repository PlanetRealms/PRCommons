package com.planetrealms.commons;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.logging.Logger;

@Getter
@RequiredArgsConstructor
public final class PRCommons {
    public static PRCommons INSTANCE;

    private final @NotNull AsyncRunner asyncRunner;
    private final Logger logger = Logger.getLogger("PRCommons");

    public static PRCommons init(@NotNull PRCommons instance) {
        if (INSTANCE != null)
            throw new IllegalStateException("PRCommons is already initialized");
        INSTANCE = instance;
        return INSTANCE;
    }
}
