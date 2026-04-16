package gg.mylittleplanet.commons;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.logging.Logger;

@Getter
@RequiredArgsConstructor
public final class MLPCommons {
    public static MLPCommons INSTANCE;

    private final @NotNull AsyncRunner asyncRunner;
    private final Logger logger = Logger.getLogger("MLPCommons");

    public static MLPCommons init(@NotNull MLPCommons instance) {
        if (INSTANCE != null)
            throw new IllegalStateException("MLPCommons is already initialized");
        INSTANCE = instance;
        return INSTANCE;
    }
}