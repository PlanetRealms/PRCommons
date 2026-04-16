package gg.mylittleplanet.commons.logger;

import org.jetbrains.annotations.NotNull;

public interface DebugSource {
    @NotNull String name();

    /** Override to provide a shorter prefix in error codes. Defaults to name(). */
    default @NotNull String errorCodePrefix() {
        return name();

    }
}
