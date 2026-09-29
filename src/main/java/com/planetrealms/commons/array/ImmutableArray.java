package com.planetrealms.commons.array;

import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Iterator;

public class ImmutableArray<T> {
    private final @NotNull T[] array;

    private ImmutableArray(@NotNull T[] a) {
        array = Arrays.copyOf(a, a.length);
    }

    public static <T> ImmutableArray<T> from(@NotNull T[] a) {
        return new ImmutableArray<>(a);
    }

    public T get(int index) {
        return array[index];
    }

    public @NotNull Iterator<T> iterator() {
        return new Iterator<>() {
            private int currentIndex = 0;

            @Override
            public boolean hasNext() {
                return currentIndex < array.length;
            }

            @Override
            public T next() {
                return array[currentIndex++];
            }
        };
    }

    public int length() {
        return array.length;
    }
}
