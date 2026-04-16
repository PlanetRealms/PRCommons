package gg.mylittleplanet.commons.logger;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

@Getter
@RequiredArgsConstructor
public enum DebugLevel {
    TRACE(0), DEBUG(1), INFO(2), WARN(3), ERROR(4);
    
    private final int priority;

    public boolean isEnabled(@NotNull DebugLevel minLevel) {
        return this.getPriority() >= minLevel.getPriority();
    }
}
