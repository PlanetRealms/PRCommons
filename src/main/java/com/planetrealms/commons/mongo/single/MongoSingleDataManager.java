package com.planetrealms.commons.mongo.single;

import dev.morphia.Datastore;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static com.planetrealms.commons.PRCommons.INSTANCE;

/**
 * A Morphia-backed implementation for a single value.
 */
@RequiredArgsConstructor
@Getter
public abstract class MongoSingleDataManager<T extends MongoSingleData> {
    private final @NotNull Logger logger = INSTANCE.getLogger();
    private final @NotNull Datastore datastore;
    private final @NotNull Class<T> entityClass;

    @Getter(value = AccessLevel.NONE)
    private final @NotNull AtomicReference<@Nullable T> dataReference = new AtomicReference<>();

    /**
     * Sets the entity to the manager, but does NOT save it to database.
     *
     * @param dataToSet
     *            The entity to set
     */
    public void set(@Nullable T dataToSet) {
        this.dataReference.set(dataToSet);
    }

    /**
     * Sets the entity to the manager and saves it to the database.
     *
     * @param dataToSet
     *            The entity to set
     */
    public void setAndSave(@Nullable T dataToSet) {
        if (dataToSet != null)
            this.datastore.save(dataToSet);
        else if (this.dataReference.get() != null)
            this.datastore.delete(this.dataReference.get());

        this.dataReference.set(dataToSet);
    }

    /**
     * Saves the entity from the manager in the current state. Will not save to
     * database if the current state is null.
     */
    public void save() {
        final T dataToSave = this.dataReference.get();
        if (dataToSave != null)
            this.datastore.save(dataToSave);
    }

    public @Nullable T getData() {
        return this.dataReference.get();
    }

    /**
     * Create a value if it doesn't exist in the database.
     *
     * @param dataToCreate
     *            Data to create
     * @return Whether the operation was successful or not.
     */
    public boolean createIfNotExists(@NotNull T dataToCreate) {
        try {
            this.datastore.insert(dataToCreate);
        } catch (Exception e) {
            return false;
        }

        this.dataReference.set(dataToCreate);
        return true;
    }

    /**
     * Attempts to delete the data from database.
     *
     * @return Whether the deletion was successful or not.
     */
    public boolean delete() {
        this.dataReference.set(null);
        return this.datastore.find(this.entityClass)
                .findAndDelete() != null;
    }

    /**
     * Loads the entity from MongoDB.
     *
     * @return true if the load operation was successful
     */
    public boolean loadAction() {
        this.dataReference.set(null);

        final T data = this.datastore.find(this.entityClass)
                .first();
        if (data == null)
            return false; // data not found

        this.dataReference.set(data);
        return true;
    }
}
