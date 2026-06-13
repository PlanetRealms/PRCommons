package com.planetrealms.commons;

import org.jetbrains.annotations.NotNull;

@FunctionalInterface
public interface AsyncRunner {
    void runAsync(@NotNull Runnable task);
}
