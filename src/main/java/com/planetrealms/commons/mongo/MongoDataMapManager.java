
package com.planetrealms.commons.mongo;

import com.google.common.cache.Cache;
import com.google.common.collect.Sets;
import com.mongodb.client.model.Projections;
import com.planetrealms.commons.data.DataMapManager;
import dev.morphia.Datastore;
import dev.morphia.query.MorphiaCursor;
import dev.morphia.query.filters.Filters;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.Binary;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import static com.planetrealms.commons.PRCommons.INSTANCE;

/**
 * A Morphia-backed implementation of DataMapManager that provides efficient
 * storage and retrieval of key-value pairs using Morphia's entity mapping.
 *
 * <p>
 * This implementation offers:
 * <ul>
 * <li>Incremental updates: only changed data is persisted</li>
 * <li>Efficient deletion using Morphia's entity management</li>
 * <li>Bulk operation support for multiple simultaneous updates</li>
 * <li>Partial loading for specific keys</li>
 * <li>Change tracking to minimize database operations</li>
 * </ul>
 *
 * <p>
 * Entities used must be annotated with Morphia's {@code @Entity}.
 *
 * @param <K>
 *            The type of map keys
 * @param <V>
 *            The entity type, must have @Id field exposed for lookup
 */
@RequiredArgsConstructor
@Getter
public abstract class MongoDataMapManager<K, V> extends DataMapManager<K, V> {
    protected final @NotNull Logger logger = INSTANCE.getLogger();
    protected final @NotNull Datastore datastore;
    protected final @NotNull Class<V> entityClass;
    protected final @NotNull Function<K, Object> keyToId; // Used to convert map key to Morphia ID

    public MongoDataMapManager(@NotNull Cache<K, V> mapType, @NotNull Datastore datastore,
            @NotNull Class<V> entityClass, @NotNull Function<K, Object> keyToId) {
        super(mapType.asMap());
        this.datastore = datastore;
        this.entityClass = entityClass;
        this.keyToId = keyToId;
    }

    /**
     * Tracks keys of modified/added entries for incremental persistence.
     */
    protected final Set<K> modifiedKeys = Sets.newConcurrentHashSet();
    /**
     * Tracks keys of deleted entries for incremental persistence.
     */
    protected final Set<K> deletedKeys = Sets.newConcurrentHashSet();

    {
        this.scheduleSaving(this::saveAction);
    }

    public boolean addToCache(@NotNull K key, @NotNull V value) {
        return super.add(key, value);
    }

    /**
     * Adds or updates an entry and marks it for saving.
     *
     * @param key
     *            The key being modified
     * @param value
     *            The new value
     * @return true if the entry was added/changed, false otherwise
     */
    @Override
    public boolean add(@NotNull K key, @NotNull V value) {
        modifiedKeys.add(key);
        deletedKeys.remove(key);
        return super.add(key, value);
    }

    /**
     * Removes an entry and marks it for deletion.
     *
     * @param key
     *            The key being removed
     * @return true if removed, false otherwise
     */
    @Override
    public boolean remove(@NotNull K key) {
        deletedKeys.add(key);
        modifiedKeys.remove(key);
        return super.remove(key);
    }

    public boolean removeFromCache(@NotNull K key) {
        return super.remove(key);
    }

    public @Nullable V getFromCache(@NotNull K key) {
        return super.get(key);
    }

    /**
     * Creates a new entity instance for the given key. This method should be
     * overridden by subclasses to provide specific entity creation logic.
     * <p>
     * If the method returns null or is not overridden, the manager will not create
     * a new entity if the key is not found in the cache nor the database.
     *
     * @param key
     *            The key for which to create a new entity
     * @return A new instance of V, or null if not applicable
     */
    public @Nullable V createNew(@NotNull K key) {
        return null;
    }

    /**
     * Retrieves an entity by its key, loading it from the database if not found in
     * memory. If the entity does not exist, a new instance is created using
     * {@link #createNew(Object)}.
     *
     * @param key
     *            The key to retrieve
     * @param cache
     *            Whether to cache the loaded entity in memory
     * @return The entity instance, either loaded or newly created
     * @see #createNew(Object)
     */
    public @Nullable V get(@NotNull K key, boolean cache) {
        // First check if this key has been deleted
        if (deletedKeys.contains(key))
            return null;

        // Check if we already have this entity in memory
        V value = super.get(key);

        // If not in memory, try to load it from the database
        if (value == null) {
            final Map<K, V> loaded = this.loadPartial(Collections.singleton(key));
            value = loaded.get(key);

            // If still not found, create a new entity
            if (value == null) {
                value = this.createNew(key);
                if (value != null) {
                    if (cache)
                        this.add(key, value);

                    final V finalValue = value;
                    INSTANCE.getAsyncRunner()
                            .runAsync(() -> this.saveValue(finalValue));
                }
            } else if (cache) {
                // Add to our in-memory map if loaded from database
                // will be automatically saved to db in the next save cycle
                this.add(key, value);
            }
        }

        return value;
    }

    /**
     * Retrieves an entity by its key, loading it from the database if not found in
     * memory. If the entity does not exist, a new instance is created using
     * {@link #createNew(Object)}.
     *
     * @param key
     *            The key to retrieve
     * @return The entity instance, either loaded or newly created
     * @see #createNew(Object)
     */
    @Override
    public @Nullable V get(@NotNull K key) {
        return this.get(key, true);
    }

    /**
     * Schedules periodic saving of the map data. Implementation should be provided
     * by a concrete subclass.
     *
     * @param saveAction
     *            The action to execute for saving
     */
    public abstract void scheduleSaving(final @NotNull Runnable saveAction);

    /**
     * Saves a single value to the datastore immediately.
     *
     * @param value
     *            The value to save
     * @return true if save was successful, false otherwise
     */
    public boolean saveValue(@NotNull V value) {
        try {
            this.getDatastore()
                    .save(value);
            return true;
        } catch (Exception e) {
            logger.severe("Failed to save value " + value + ": " + e.getMessage());
            return false;
        }
    }

    /**
     * Performs an incremental save: persists new/modified entities and deletes
     * removed entities.
     *
     * @return true if operation was successful, false otherwise
     */
    public boolean saveAction() {
        try {
            // Save or update changed entries
            for (K key : modifiedKeys) {
                final V value = super.get(key);
                if (value != null) {
                    datastore.save(value);
                }
            }
            // Delete removed entries by ID
            for (K key : deletedKeys) {
                final Object id = keyToId.apply(key);
                datastore.find(entityClass)
                        .filter(Filters.eq("_id", id))
                        .delete();
            }
            // Reset tracking sets after save
            modifiedKeys.clear();
            deletedKeys.clear();
            return true;
        } catch (Exception e) {
            logger.log(Level.SEVERE,
                    "Failed to save map updates with Morphia for " + entityClass.getSimpleName(), e);
            return false;
        }
    }

    /**
     * Bulk persists all values in the map. Replaces current database state.
     *
     * @return true if load was successful, false otherwise
     */
    public boolean loadAction() {
        try (MorphiaCursor<V> loaded = datastore.find(entityClass)
                .iterator()) {
            final Map<K, V> result = new HashMap<>();

            while (loaded.hasNext()) {
                final V value = loaded.next();
                // Assume V provides a public getKey() that returns K, or adapt as needed
                // This requires your V entity to provide a mapping method for the key
                final K key = extractKeyFromValue(value);
                result.put(key, value);
            }
            this.set(result);
            modifiedKeys.clear();
            deletedKeys.clear();
            return true;
        } catch (Exception e) {
            logger.log(Level.SEVERE,
                    "Failed to load map from Morphia for " + entityClass.getSimpleName(), e);
            return false;
        }
    }

    /**
     * Loads entries for specific keys only.
     *
     * @param keys
     *            The set of keys to fetch
     * @return Map of loaded entities
     */
    public @NotNull Map<K, V> loadPartial(Collection<K> keys) {
        final Map<K, V> result = new HashMap<>();
        try {
            for (K key : keys) {
                final Object id = keyToId.apply(key);
                final V value = datastore.find(entityClass)
                        .filter(Filters.eq("_id", id))
                        .first();
                if (value != null) {
                    result.put(key, value);
                }
            }
        } catch (Exception e) {
            logger.log(Level.SEVERE,
                    "Failed to load partial map from Morphia for " + entityClass.getSimpleName(), e);
        }
        return result;
    }

    /**
     * Helper for extracting a map key from an entity.
     * <p>
     * Override this method or pass in a Function if your key extraction differs.
     * </p>
     *
     * @param value
     *            The entity value
     * @return The map key
     */
    protected abstract @NotNull K extractKeyFromValue(@NotNull V value);

    /**
     * Extracts a specific field from all players in the database.
     * <p>
     * This creates a map of UUID to the requested field value. If the key is not
     * UUID, you must override the objectToKey method to convert the ID type to K.
     *
     * @param fieldName
     *            The name of the field to extract
     * @param <T>
     *            The type of the field value
     * @return A map of player UUIDs to their field values
     */
    @Unmodifiable
    public <T> @NotNull Map<K, @Nullable T> extractValueFromDB(@NotNull String fieldName, @NotNull Class<T> fieldType) {
        final Map<K, T> result = new HashMap<>();

        try {
            final String collectionName = this.getDatastore()
                    .getCollection(entityClass)
                    .getNamespace()
                    .getCollectionName();
            final List<Document> documents = this.getDatastore()
                    .getDatabase()
                    .getCollection(collectionName)
                    .find()
                    .projection(Projections.include("_id", fieldName))
                    .into(new ArrayList<>());

            for (Document doc : documents) {
                final Object id = doc.get("_id");
                final K key = this.objectToKey(id);

                if (key == null)
                    continue; // Skip if key conversion failed

                final T value = doc.get(fieldName, fieldType);

                result.put(key, value);
            }
            return result;
        } catch (Exception e) {
            logger.severe("Failed to extract field '" + fieldName +
                    "' from database: " + e.getMessage());
            return Collections.emptyMap();
        }
    }

    /**
     * Converts an ID object from the database to a key of type K.
     * <p>
     * This method should be overridden if your key type is not UUID.
     * </p>
     *
     * @param id
     *            The ID object from the database
     * @return The converted key, or null if conversion fails
     */
    @SuppressWarnings("unchecked")
    public @Nullable K objectToKey(@NotNull Object id) {
        K key;
        if (id instanceof Binary binary) {
            // Handle UUIDs stored as Binary (standard representation in MongoDB)
            final ByteBuffer bb = ByteBuffer.wrap(binary.getData());
            key = (K) new UUID(bb.getLong(), bb.getLong());
        } else {
            // Handle UUIDs stored as Strings (less efficient, but possible)
            key = (K) UUID.fromString(id.toString());
        }

        return key;
    }

    @Override
    public @NotNull V getOrThrow(@NotNull K key) {
        return this.getOrThrow(key, () -> new NoSuchElementException("No value found for key: " + key));
    }

    @Override
    public <X extends Throwable> @NotNull V getOrThrow(@NotNull K key, @NotNull Supplier<@NotNull X> exception)
            throws X {
        final V value = this.get(key);
        if (value == null)
            throw exception.get();
        return value;
    }
}
