package com.planetrealms.commons.data.indexed;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * A type-safe index definition for {@link IndexedDataMapManager}.
 * <p>
 * Each index has a human-readable name, a key extractor function, and an
 * optional updater function. Indexes can be immutable (read-only) or mutable
 * (updatable).
 *
 * @param <T>
 *            the type of the indexed value
 * @param <K>
 *            the type of the index key
 */
@Getter
@ToString
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class DataIndex<T, K> {

    /**
     * A human-readable name for debugging and error messages.
     */
    private final @NotNull String name;
    /**
     * The type of the indexed value.
     */
    private final @NotNull Class<T> dataType;

    /**
     * A function that extracts the index key from a value.
     */
    private final @NotNull Function<T, K> extractor;

    /**
     * A function that updates the index key on a value.
     * <p>
     * For immutable indexes, this throws {@link UnsupportedOperationException}.
     */
    private final @NotNull BiConsumer<T, K> updater;

    /**
     * Create an immutable (read-only) index definition.
     * <p>
     * Attempting to update this index via {@link #update(Object, Object)} will
     * throw {@link UnsupportedOperationException}.
     *
     * @param name
     *            a human-readable name for debugging and error messages
     * @param extractor
     *            a function that extracts the index key from a value
     * @param <T>
     *            the type of the indexed value
     * @param <K>
     *            the type of the index key
     * @return a new immutable index definition
     */
    public static <T, K> @NotNull DataIndex<T, K> ofImmutable(
            @NotNull final String name,
            @NotNull final Class<T> dataType,
            @NotNull final Function<T, K> extractor) {
        return new DataIndex<>(
                name,
                dataType,
                extractor,
                (_, ignored) -> {
                    throw new UnsupportedOperationException(
                            "Index is immutable: " + name);
                });
    }

    /**
     * Create a mutable (updatable) index definition.
     * <p>
     * The updater function is called when {@link #update(Object, Object)} is
     * invoked on the manager to keep the index in sync with the value.
     *
     * @param name
     *            a human-readable name for debugging and error messages
     * @param extractor
     *            a function that extracts the index key from a value
     * @param updater
     *            a function that updates the index key on a value
     * @param <T>
     *            the type of the indexed value
     * @param <K>
     *            the type of the index key
     * @return a new mutable index definition
     */
    public static <T, K> @NotNull DataIndex<T, K> ofMutable(
            @NotNull final String name,
            @NotNull final Class<T> dataType,
            @NotNull final Function<T, K> extractor,
            @NotNull final BiConsumer<T, K> updater) {
        return new DataIndex<>(name, dataType, extractor, updater);
    }

    /**
     * Check if this index can handle the given class type.
     *
     * @param clazz
     *            the class to check
     * @return true if this index can handle the class, false otherwise
     */
    public boolean canHandle(@NotNull final Class<?> clazz) {
        return dataType.isAssignableFrom(clazz);
    }

    /**
     * Extract the index key from a value.
     *
     * @param value
     *            the value to extract the key from
     * @return the extracted key (never null)
     * @throws NullPointerException
     *             if the extractor returns null
     */
    public @NotNull K extract(@NotNull final T value) {
        return Objects.requireNonNull(
                extractor.apply(value),
                () -> "Index '" + name + "' returned null.");
    }

    /**
     * Update the index key on a value.
     * <p>
     * For immutable indexes, this method throws
     * {@link UnsupportedOperationException}.
     *
     * @param value
     *            the value to update
     * @param key
     *            the new index key
     * @throws UnsupportedOperationException
     *             if this index is immutable
     */
    public void update(
            @NotNull final T value,
            @NotNull final K key) {
        updater.accept(value, key);
    }
}
