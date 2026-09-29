package com.planetrealms.commons.data.indexed;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * A generic manager that maintains a primary map and multiple secondary
 * indexes.
 *
 * @param <ID>
 *            the type of the primary key
 * @param <T>
 *            the type of the stored value
 */
public abstract class IndexedDataMapManager<ID, T> {
    private final Map<ID, T> values = new HashMap<>();
    private final Map<DataIndex<T, ?>, Map<Object, Set<ID>>> indexes = new HashMap<>();

    private final Function<T, ID> primaryKeyExtractor;

    /**
     * Create a new indexed manager.
     *
     * @param primaryKeyExtractor
     *            the function that extracts the primary key from a value
     * @param dataIndexes
     *            the indexes to register immediately
     */
    @SafeVarargs
    protected IndexedDataMapManager(
            @NotNull final Function<@NotNull T, @NotNull ID> primaryKeyExtractor,
            @NotNull final DataIndex<? extends @NotNull T, ? extends @NotNull Object>... dataIndexes) {
        this.primaryKeyExtractor = primaryKeyExtractor;

        for (final DataIndex<? extends T, ?> index : dataIndexes)
            this.addIndex(index);
    }

    /**
     * Register a new index. Existing values are indexed immediately.
     *
     * @param index
     *            the index to register
     * @throws IllegalArgumentException
     *             if an index with the same identity is already registered
     */
    public final void addIndex(@NotNull final DataIndex<? extends @NotNull T, ? extends @NotNull Object> index) {
        if (indexes.containsKey(index)) {
            throw new IllegalArgumentException(
                    "Index already registered: " + index.getName());
        }

        final Map<Object, Set<ID>> indexMap = new HashMap<>();

        for (final Map.Entry<ID, T> entry : values.entrySet())
            addToIndex(indexMap, index, entry.getKey(), entry.getValue());

        indexes.put((DataIndex<T, ?>) index, indexMap);
    }

    /**
     * Add a value to the manager.
     *
     * @param value
     *            the value to add
     * @return {@code true} if the value was added, {@code false} if a value with
     *         the same primary key already exists
     * @throws NullPointerException
     *             if the value is null
     */
    public final boolean add(@NotNull final T value) {
        final ID id = primaryKeyExtractor.apply(value);

        if (values.containsKey(id))
            return false;

        values.put(id, value);

        for (final Map.Entry<? extends DataIndex<? extends @NotNull T, ?>, Map<Object, Set<ID>>> entry : indexes
                .entrySet()) {
            final DataIndex<? extends T, ?> index = entry.getKey();
            if (!index.canHandle(value.getClass()))
                continue;

            addToIndex(entry.getValue(), index, id, value);
        }

        return true;
    }

    /**
     * Remove a value by its primary key.
     *
     * @param id
     *            the primary key of the value to remove
     * @return {@code true} if the value was removed, {@code false} if no value with
     *         that key existed
     */
    public final boolean removeByKey(@NotNull final ID id) {
        final T value = values.remove(id);
        if (value == null)
            return false;

        for (final Map.Entry<? extends DataIndex<? extends @NotNull T, ?>, Map<Object, Set<ID>>> entry : indexes
                .entrySet()) {
            final DataIndex<? extends T, ?> index = entry.getKey();
            if (!index.canHandle(value.getClass()))
                continue;

            removeFromIndex(entry.getValue(), index, id, value);
        }

        return true;
    }

    /**
     * Remove a value by instance.
     *
     * @param value
     *            the value to remove
     * @return {@code true} if the value was removed, {@code false} if it was not
     *         present
     */
    public final boolean removeByInstance(@NotNull final T value) {
        return this.removeByKey(primaryKeyExtractor.apply(value));
    }

    /**
     * Update the index key for a value.
     *
     * @param value
     *            the value to update
     * @param index
     *            the index to update
     * @param newKey
     *            the new index key
     * @throws IllegalArgumentException
     *             if the value is not managed by this manager
     */
    public final <K> void updateByValue(
            @NotNull final T value,
            @NotNull final DataIndex<? extends @NotNull T, @NotNull K> index,
            @NotNull final K newKey) {
        final ID id = primaryKeyExtractor.apply(value);
        this.updateByKey(id, index, newKey);
    }

    /**
     * Update the index key for a value by its primary key.
     *
     * @param id
     *            the primary key of the value to update
     * @param index
     *            the index to update
     * @param newKey
     *            the new index key
     * @throws IllegalArgumentException
     *             if the value is not managed by this manager
     */
    public final <K, TT extends T> void updateByKey(
            @NotNull final ID id,
            @NotNull final DataIndex<@NotNull TT, @NotNull K> index,
            @NotNull final K newKey) {
        final TT managedValue = (TT) values.get(id);

        if (managedValue == null) {
            throw new IllegalArgumentException(
                    "Value is not managed by this manager: " + id);
        }

        final Map<Object, Set<ID>> indexMap = this.getIndexMap(index);
        final K oldKey = index.extract(managedValue);

        if (Objects.equals(oldKey, newKey))
            return;

        final Set<ID> oldIds = indexMap.get(oldKey);

        if (oldIds != null) {
            oldIds.remove(id);

            if (oldIds.isEmpty())
                indexMap.remove(oldKey);
        }

        index.update(managedValue, newKey);

        indexMap
                .computeIfAbsent(newKey, ignored -> new LinkedHashSet<>())
                .add(id);
    }

    /**
     * Get a value by its primary key.
     *
     * @param id
     *            the primary key
     * @return the value, or {@code null} if not found
     */
    public final @Nullable T get(@NotNull final ID id) {
        return values.get(id);
    }

    /**
     * Get multiple values by their primary keys.
     *
     * @param ids
     *            the primary keys
     * @return an unmodifiable set of matching values (possibly empty)
     */
    @Unmodifiable
    public final @NotNull Set<@NotNull T> get(@NotNull final Collection<@NotNull ID> ids) {
        final Set<T> result = new LinkedHashSet<>();

        for (final ID id : ids) {
            final T value = values.get(id);

            if (value != null)
                result.add(value);
        }

        return Collections.unmodifiableSet(result);
    }

    /**
     * Get all values matching an index key.
     *
     * @param index
     *            the index to query
     * @param key
     *            the index key
     * @return an unmodifiable set of matching values (possibly empty)
     * @throws IllegalArgumentException
     *             if the index is not registered
     */
    public final <K> @NotNull Set<@NotNull T> findBy(
            @NotNull final DataIndex<@NotNull T, @NotNull K> index,
            @NotNull final K key) {
        final Map<Object, Set<ID>> indexMap = this.getIndexMap(index);
        final Set<ID> ids = indexMap.getOrDefault(key, Set.of());

        final Set<T> result = new LinkedHashSet<>();

        for (final ID id : ids) {
            final T value = values.get(id);

            if (value != null)
                result.add(value);
        }

        return Collections.unmodifiableSet(result);
    }

    /**
     * Get a single value by an index key.
     * <p>
     * Throws if the index contains more than one value for the given key.
     *
     * @param index
     *            the index to query
     * @param key
     *            the index key
     * @return the matching value, or {@code null} if not found
     * @throws IllegalStateException
     *             if more than one value matches the key
     * @throws IllegalArgumentException
     *             if the index is not registered
     */
    public final <K> @Nullable T getBy(
            @NotNull final DataIndex<@NotNull T, @NotNull K> index,
            @NotNull final K key) {
        final Set<T> result = this.findBy(index, key);

        if (result.isEmpty())
            return null;

        if (result.size() > 1) {
            throw new IllegalStateException(
                    "Index '" + index.getName()
                            + "' is not unique for key '" + key + "'.");
        }

        return result.iterator()
                .next();
    }

    /**
     * Clear all values and indexes.
     */
    public final void clear() {
        values.clear();
        indexes.values()
                .forEach(Map::clear);
    }

    /**
     * Get the number of stored values.
     *
     * @return the number of values
     */
    public final int size() {
        return values.size();
    }

    /**
     * Check if the manager is empty.
     *
     * @return {@code true} if no values are stored
     */
    public final boolean isEmpty() {
        return values.isEmpty();
    }

    /**
     * Get an unmodifiable collection of all stored values.
     *
     * @return a collection of all values
     */
    @Unmodifiable
    public final @NotNull Collection<T> getValues() {
        return Collections.unmodifiableCollection(values.values());
    }

    /**
     * Get an unmodifiable set of all primary keys.
     *
     * @return a set of all primary keys
     */
    @Unmodifiable
    public final @NotNull Set<@NotNull ID> getKeys() {
        return Collections.unmodifiableSet(values.keySet());
    }

    /**
     * Get an unmodifiable map of primary key to value.
     *
     * @return a map copy of all stored values
     */
    @Unmodifiable
    public final @NotNull Map<@NotNull ID, @NotNull T> getMap() {
        return Map.copyOf(values);
    }

    @SuppressWarnings("unchecked")
    private static <ID, T> void addToIndex(
            @NotNull final Map<@NotNull Object, @NotNull Set<@NotNull ID>> indexMap,
            @NotNull final DataIndex<? extends @NotNull T, ? extends @NotNull Object> index,
            @NotNull final ID id,
            @NotNull final T value) {
        final Object key = ((DataIndex<T, Object>) index).extract(value);

        indexMap
                .computeIfAbsent(key, ignored -> new LinkedHashSet<>())
                .add(id);
    }

    @SuppressWarnings("unchecked")
    private static <ID, T> void removeFromIndex(
            @NotNull final Map<@NotNull Object, @NotNull Set<@NotNull ID>> indexMap,
            @NotNull final DataIndex<? extends @NotNull T, ? extends @NotNull Object> index,
            @NotNull final ID id,
            @NotNull final T value) {
        final Object key = ((DataIndex<T, Object>) index).extract(value);
        final Set<ID> ids = indexMap.get(key);
        if (ids == null)
            return;

        ids.remove(id);

        if (ids.isEmpty())
            indexMap.remove(key);
    }

    private @NotNull Map<@NotNull Object, @NotNull Set<@NotNull ID>> getIndexMap(
            @NotNull final DataIndex<? extends @NotNull T, ? extends @NotNull Object> index) {
        final Map<Object, Set<ID>> indexMap = indexes.get(index);

        if (indexMap == null) {
            throw new IllegalArgumentException(
                    "Index was not registered: " + index.getName());
        }

        return indexMap;
    }
}
