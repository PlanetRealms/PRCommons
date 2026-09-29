package com.planetrealms.commons.mongo;

import com.google.common.cache.Cache;
import com.google.common.collect.Sets;
import com.mongodb.client.model.Projections;
import com.planetrealms.commons.PRCommons;
import com.planetrealms.commons.data.DataMapManager;
import dev.morphia.Datastore;
import dev.morphia.DeleteOptions;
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
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A Morphia-backed implementation of DataMapManager that provides efficient
 * storage and retrieval of key-list pairs using Morphia's entity mapping.
 *
 * <p>
 * This implementation offers:
 * <ul>
 * <li>Incremental updates: only changed data is persisted</li>
 * <li>Efficient deletion using Morphia's entity management</li>
 * <li>Bulk operation support for multiple simultaneous updates</li>
 * <li>Partial loading for specific keys</li>
 * <li>Change tracking to minimize database operations</li>
 * <li>Individual value operations within lists</li>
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
public abstract class MongoDataMapListManager<K, V> extends DataMapManager<K, List<V>> {
    private final @NotNull Logger logger = PRCommons.INSTANCE.getLogger();
    protected final @NotNull Datastore datastore;
    protected final @NotNull Class<V> entityClass;
    protected final @NotNull String keyFieldName;
    protected final @NotNull Function<K, Object> keyToId; // Used to convert map key to Morphia ID

    public MongoDataMapListManager(@NotNull Cache<K, @NotNull List<V>> mapType,
            @NotNull Datastore datastore,
            @NotNull Class<V> entityClass,
            @NotNull String keyFieldName,
            @NotNull Function<K, @NotNull Object> keyToId) {
        super(mapType.asMap());
        this.datastore = datastore;
        this.entityClass = entityClass;
        this.keyFieldName = keyFieldName;
        this.keyToId = keyToId;
    }

    public MongoDataMapListManager(@NotNull Map<K, @NotNull List<V>> mapType,
            @NotNull Datastore datastore,
            @NotNull Class<V> entityClass,
            @NotNull String keyFieldName,
            @NotNull Function<K, @NotNull Object> keyToId) {
        super(mapType);
        this.datastore = datastore;
        this.entityClass = entityClass;
        this.keyFieldName = keyFieldName;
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

    protected static final DeleteOptions DELETE_OPTIONS = new DeleteOptions().multi(true);

    {
        this.scheduleSaving(this::saveAction);
    }

    /**
     * Adds or updates an entry and marks it for saving.
     *
     * @param key
     *            The key being modified
     * @param values
     *            The list of values
     * @return true if the entry was added/changed, false otherwise
     */
    @Override
    public boolean add(@NotNull K key, @NotNull List<V> values) {
        modifiedKeys.add(key);
        deletedKeys.remove(key);
        return super.add(key, values);
    }

    public void addToCache(@NotNull K key, @NotNull List<V> values) {
        // Add to cache without marking as modified
        super.add(key, values);
    }

    /**
     * Adds a single value to the list for the given key and marks for saving.
     * Creates a new list if the key doesn't exist.
     */
    public boolean addValue(@NotNull K key, @NotNull V value) {
        final List<V> values = super.getOrAdd(key, ArrayList::new);
        final boolean added = values.add(value);
        if (added) {
            modifiedKeys.add(key);
            deletedKeys.remove(key); // Remove from deleted if we're adding
        }
        return added;
    }

    /**
     * Removes a specific value from the list and marks for saving. If list becomes
     * empty, marks the entire key for deletion.
     */
    public boolean removeValue(@NotNull K key, @NotNull V value) {
        final List<V> values = super.get(key);
        if (values == null)
            return false;

        final boolean removed = values.remove(value);
        if (removed) {
            if (values.isEmpty()) {
                super.remove(key);
                deletedKeys.add(key);
                modifiedKeys.remove(key);
            } else {
                modifiedKeys.add(key);
            }
        }
        return removed;
    }

    /**
     * Updates a value in the list (removes old, adds new). Useful when V has
     * equals() but you need to replace the object.
     */
    public boolean updateValue(@NotNull K key, @NotNull V oldValue, @NotNull V newValue) {
        final List<V> values = super.get(key);
        if (values == null)
            return false;

        final int index = values.indexOf(oldValue);
        if (index >= 0) {
            values.set(index, newValue);
            modifiedKeys.add(key);
            return true;
        }
        return false;
    }

    /**
     * Checks if a specific value exists in the list for the given key.
     */
    public boolean containsValue(@NotNull K key, @NotNull V value) {
        final List<V> values = super.get(key);
        return values != null && values.contains(value);
    }

    /**
     * Gets all values for a key as an unmodifiable list. Use addValue/removeValue
     * for modifications to ensure proper tracking.
     */
    @Unmodifiable
    public @NotNull List<V> getValues(@NotNull K key) {
        final List<V> values = this.get(key);
        return values != null ? List.copyOf(values) : List.of();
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

    public boolean removeFromCache(@NotNull K key, @NotNull V value) {
        final List<V> values = super.get(key);
        if (values == null)
            return false;

        final boolean removed = values.remove(value);
        if (removed) {
            if (values.isEmpty()) {
                super.remove(key);
            } else {
                super.add(key, values); // Update the cache with the modified list
            }
        }
        return removed;
    }

    public @Nullable List<V> getFromCache(@NotNull K key) {
        return super.get(key);
    }

    /**
     * Creates a new empty list for the given key. This method can be overridden by
     * subclasses to provide specific initialization logic.
     *
     * @param key
     *            The key for which to create a new list
     * @return A new empty list, or null if not applicable
     */
    public @Nullable List<V> createNew(@NotNull K key) {
        return new ArrayList<>();
    }

    /**
     * Retrieves a list of entities by its key, loading it from the database if not
     * found in memory. If the list does not exist, a new empty list is created
     * using {@link #createNew(Object)}.
     *
     * @param key
     *            The key to retrieve
     * @return The list of entities, either loaded or newly created
     * @see #createNew(Object)
     */
    @Override
    public @Nullable List<V> get(@NotNull K key) {
        return this.get(key, true);
    }

    /**
     * Retrieves a list of entities by its key, with an option to cache the result.
     * If the list does not exist, a new empty list is created using
     * {@link #createNew(Object)}.
     *
     * @param key
     *            The key to retrieve
     * @param cache
     *            Whether to cache the loaded or created list in memory
     * @return The list of entities, either loaded or newly created
     * @see #createNew(Object)
     */
    public @Nullable List<V> get(@NotNull K key, boolean cache) {
        // First check if this key has been deleted
        if (deletedKeys.contains(key))
            return null;

        // Check if we already have this list in memory
        List<V> values = super.get(key);

        // If not in memory, try to load it from the database
        if (values == null) {
            final Map<K, List<V>> loaded = this.loadPartial(Collections.singleton(key));
            values = loaded.get(key);

            // If still not found, create a new empty list
            if (values == null) {
                values = this.createNew(key);
                if (values != null && cache) {
                    this.add(key, values);
                    // No need to save an empty list immediately
                }
            } else if (cache) {
                // Add to our in-memory map if loaded from database
                this.add(key, values);
            }
        }

        return values;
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
     * Saves all values in a list to the datastore immediately.
     *
     * @param values
     *            The list of values to save
     * @return true if save was successful, false otherwise
     */
    public boolean saveValues(@NotNull List<V> values) {
        try {
            for (V value : values) {
                this.getDatastore()
                        .save(value);
            }
            return true;
        } catch (Exception e) {
            logger.severe("Failed to save values: " + e.getMessage());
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
                final List<V> values = super.get(key);
                if (values != null && !values.isEmpty()) {
                    for (V value : values) {
                        datastore.save(value);
                    }
                }
            }

            // Delete removed entries by ID
            for (K key : deletedKeys) {
                final Object id = keyToId.apply(key);
                datastore.find(entityClass)
                        .filter(Filters.eq(keyFieldName, id))
                        .delete(DELETE_OPTIONS);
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
            final Map<K, List<V>> result = new HashMap<>();

            while (loaded.hasNext()) {
                final V value = loaded.next();
                final K key = extractKeyFromValue(value);

                result.computeIfAbsent(key, k -> new ArrayList<>())
                        .add(value);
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
     * @return Map of loaded entities grouped by key
     */
    public @NotNull Map<@NotNull K, @NotNull List<@NotNull V>> loadPartial(@NotNull Collection<@NotNull K> keys) {
        final Map<K, List<V>> result = new HashMap<>();
        try {
            for (K key : keys) {
                final Object id = keyToId.apply(key);
                try (MorphiaCursor<V> cursor = datastore.find(entityClass)
                        .filter(Filters.eq(keyFieldName, id))
                        .iterator()) {

                    final List<V> values = new ArrayList<>();
                    while (cursor.hasNext()) {
                        values.add(cursor.next());
                    }

                    if (!values.isEmpty()) {
                        result.put(key, values);
                    }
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
     * Extracts a specific field from all entities in the database and groups by
     * key.
     * <p>
     * This creates a map of keys to lists of the requested field values.
     *
     * @param fieldName
     *            The name of the field to extract
     * @param <T>
     *            The type of the field value
     * @return A map of keys to lists of field values
     */
    @Unmodifiable
    public <T> @NotNull Map<K, @NotNull List<@Nullable T>> extractValuesFromDB(@NotNull String fieldName,
            @NotNull Class<T> fieldType) {
        final Map<K, List<T>> result = new HashMap<>();

        try {
            final String collectionName = this.getDatastore()
                    .getCollection(entityClass)
                    .getNamespace()
                    .getCollectionName();
            final List<Document> documents = this.getDatastore()
                    .getDatabase()
                    .getCollection(collectionName)
                    .find()
                    .projection(Projections.include(keyFieldName, fieldName))
                    .into(new ArrayList<>());

            for (Document doc : documents) {
                final Object keyFieldValue = doc.get(keyFieldName);
                final K key = this.objectToKey(keyFieldValue);

                if (key == null)
                    continue; // Skip if key conversion failed

                final T value = doc.get(fieldName, fieldType);
                result.computeIfAbsent(key, k -> new ArrayList<>())
                        .add(value);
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
}
