package com.planetrealms.commons.random;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A collection that supports weighted random selection of elements.
 *
 * <p>
 * Each entry is associated with a positive weight. The probability of selecting
 * an element is proportional to its weight relative to the total weight of all
 * entries. Entries with non-positive weights are ignored by
 * {@link #add(double, Object)}.
 * </p>
 *
 * <p>
 * Note: this class is not thread-safe. Concurrent modifications require
 * external synchronization.
 * </p>
 *
 * @param <E>
 *            type of elements stored in the collection
 */
public class RandomCollection<E> {
    /**
     * Map from cumulative weight to the associated element. Keys are increasing
     * cumulative weights.
     */
    private final NavigableMap<Double, E> map = new TreeMap<>();
    /** Total of all weights currently in the collection. */
    private double total = 0;

    /**
     * Adds an element with the specified weight.
     *
     * <p>
     * If {@code weight} is less than or equal to zero, the element is ignored and
     * the collection remains unchanged.
     * </p>
     *
     * @param weight
     *            positive weight for the element; ignored if {@code <= 0}
     * @param result
     *            element to add (may be {@code null})
     * @return this collection instance for method chaining
     */
    public @NotNull RandomCollection<E> add(double weight, E result) {
        if (weight <= 0)
            return this;

        this.total += weight;
        this.map.put(this.total, result);

        return this;
    }

    public boolean isEmpty() {
        return this.map.isEmpty();
    }

    /**
     * Returns a randomly selected element based on the weights previously added.
     *
     * <p>
     * The selection is done by generating a uniform random value in
     * {@code [0, total)} and finding the first entry whose cumulative weight is
     * greater than that value.
     * </p>
     *
     * @return a randomly selected element (may be {@code null} if a {@code null}
     *         value was stored)
     * @throws IllegalStateException
     *             if the collection contains no entries
     */
    public @Nullable E next() {
        if (map.isEmpty())
            throw new IllegalStateException("RandomCollection is empty");
        final double value = ThreadLocalRandom.current()
                .nextDouble() * total;
        Map.Entry<Double, E> entry = map.higherEntry(value);
        // defensive fallback (shouldn't be necessary if value < total)
        if (entry == null)
            entry = map.lastEntry();
        return entry.getValue();
    }
}
