package com.planetrealms.commons.utils;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Functional interface for objects that can produce an independent copy of themselves.
 *
 * @param <T> the type of object returned by the copy operation
 */
@FunctionalInterface
public interface Copyable<T> {

    /**
     * Creates and returns a copy of this object.
     *
     * @return a copy of this object
     */
    @NotNull T copy();

    /**
     * Copies all elements of a collection into a new mutable {@link ArrayList}.
     *
     * @param source the source collection of copyable elements
     * @param <E>    the element type
     * @return a new mutable list containing copied elements
     */
    static <E extends Copyable<E>> @NotNull List<E> copyList(@NotNull Collection<E> source) {
        final List<E> list = new ArrayList<>(source.size());
        for (E element : source)
            list.add(element.copy());
        return list;
    }
}
