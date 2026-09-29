package com.planetrealms.commons.mongo;

import com.google.common.collect.Sets;
import com.planetrealms.commons.PRCommons;
import com.planetrealms.commons.data.DataManager;
import dev.morphia.Datastore;
import dev.morphia.query.MorphiaCursor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A Morphia-backed implementation of DataManager for managing persistence of
 * entity collections.
 *
 * <p>
 * This implementation provides efficient saving and loading of entities using
 * Morphia ORM, with support for incremental updates and full collection
 * synchronization. It handles automatic object-document mapping for any class
 * annotated with Morphia's {@code @Entity}.
 *
 * @param <T>
 *            The type of entity being managed, must be annotated with Morphia's
 *            {@code @Entity}
 */
@Getter
@RequiredArgsConstructor
public abstract class MongoDataManager<T> extends DataManager<T> {
    protected final @NotNull Logger logger = PRCommons.INSTANCE.getLogger();
    protected final @NotNull Datastore datastore;
    protected final @NotNull Class<T> entityClass;

    /**
     * Tracks entities that have been modified and need to be saved
     */
    protected final Set<T> addedValues = Sets.newConcurrentHashSet();

    /**
     * Tracks entities that have been removed and need to be deleted from the
     * database
     */
    protected final Set<T> removedValues = Sets.newConcurrentHashSet();

    {
        this.scheduleSaving(this::saveAction);
    }

    /**
     * Adds an entity to the manager and marks it for saving.
     *
     * @param data
     *            The entity to add
     * @return true if the entity was added, false if it was already present
     */
    @Override
    public boolean add(@NotNull T data) {
        final boolean changed = super.add(data);
        if (changed) {
            addedValues.add(data);
            removedValues.remove(data);
        }
        return changed;
    }

    /**
     * Adds an entity to the manager without marking it for saving. Useful for cases
     * where we just want to cache an entity without saving it to the database.
     *
     * @param data
     *            The entity to add to cache
     * @return true if the entity was added, false if it was already present
     */
    public boolean addToCache(@NotNull T data) {
        return super.add(data);
    }

    /**
     * Removes an entity from the manager and marks it for deletion.
     *
     * @param data
     *            The entity to remove
     * @return true if the entity was removed, false if it wasn't present
     */
    @Override
    public boolean remove(@NotNull T data) {
        final boolean changed = super.remove(data);
        if (changed) {
            removedValues.add(data);
            addedValues.remove(data);
        }
        return changed;
    }

    /**
     * Removes an entity from the manager without marking it for deletion. Useful
     * for cases where we just want to uncache an entity without deleting it from
     * the database.
     *
     * @param data
     *            The entity to remove from cache
     * @return true if the entity was removed, false if it wasn't present
     */
    public boolean removeFromCache(@NotNull T data) {
        return super.remove(data);
    }

    /**
     * Marks all values for deletion.
     */
    @Override
    public void clear() {
        this.removedValues.addAll(this.getSet());
        super.clear();
    }

    /**
     * Adds all the values of the collection into the manager and marks them for
     * saving.
     *
     * @param data
     *            Collection of data to add
     * @return Duplicate values
     */
    @Override
    public @NotNull Collection<T> addAll(@NotNull Collection<T> data) {
        final Set<T> modified = new HashSet<>(data);
        final Collection<T> duplicates = super.addAll(data);

        modified.removeAll(duplicates);

        this.addedValues.addAll(modified);

        return duplicates;
    }

    /**
     * Schedules periodic saving of the entities. Implementation should be provided
     * by concrete classes.
     *
     * @param saveAction
     *            The action to execute for saving
     */
    public abstract void scheduleSaving(final @NotNull Runnable saveAction);

    /**
     * Saves all current entities to MongoDB using Morphia. Handles both updates to
     * existing entities and removal of deleted entities.
     *
     * @return true if the save operation was successful
     */
    public boolean saveAction() {
        try {
            // Save all current entities
            for (T value : this.getSet())
                datastore.save(value);

            // Clean up removed entities
            for (T value : removedValues)
                datastore.delete(value);

            // Clear tracking sets after successful save
            addedValues.clear();
            removedValues.clear();
            return true;
        } catch (Exception e) {
            logger.log(Level.SEVERE,
                    "Failed to save data to MongoDB for " + entityClass.getSimpleName(), e);
            return false;
        }
    }

    /**
     * Loads all entities of the managed type from MongoDB. Replaces the current set
     * with the loaded entities.
     *
     * @return true if the load operation was successful
     */
    public boolean loadAction() {
        try (MorphiaCursor<T> cursor = datastore.find(entityClass)
                .iterator()) {
            final List<T> loaded = cursor.toList();
            this.set(loaded);

            // Clear tracking sets after successful load
            addedValues.clear();
            removedValues.clear();
            return true;
        } catch (Exception e) {
            logger.log(Level.SEVERE,
                    "Failed to load data from MongoDB for " + entityClass.getSimpleName(), e);
            return false;
        }
    }
}
