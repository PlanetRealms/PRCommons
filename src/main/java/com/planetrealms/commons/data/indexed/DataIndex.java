package com.planetrealms.commons.data.indexed;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

/**
 * A type-safe index definition for {@link IndexedDataMapManager}.
 *
 * @param <T> the type of the indexed value
 * @param <K> the type of the index key
 */
@ToString
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class DataIndex<T, K> {
    /**
     * @return The human-readable name of this index.
     */
    @Getter
    private final @NotNull String name;
    private final @NotNull Function<@NotNull T, @NotNull K> extractor;

    /**
     * Create a new index definition.
     *
     * @param name      a human-readable name for debugging and error messages
     * @param extractor a function that extracts the index key from a value
     * @return a new index definition
     */
    public static <T, K> @NotNull DataIndex<@NotNull T, @NotNull K> of(
            @NotNull final String name,
            @NotNull final Function<@NotNull T, @NotNull K> extractor
    ) {
        return new DataIndex<>(name, extractor);
    }

    /**
     * Extract the index key from a value.
     *
     * @param value the value to extract the key from
     * @return the extracted key
     */
    public @NotNull K extract(@NotNull final T value) {
        return extractor.apply(value);
    }
}