package com.planetrealms.commons.data;

import com.google.gson.Gson;
import com.planetrealms.commons.PRCommons;
import com.planetrealms.commons.file.FileLoader;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A single data manager with saving capabilities. This class provides methods
 * to save and load a single object to a file.
 *
 * @param <T>
 *            Type of the object.
 */
@RequiredArgsConstructor
@Getter
public abstract class SavingSingleDataManager<T> {
    private final @NotNull FileLoader fileLoader;
    private final @NotNull Logger logger = PRCommons.INSTANCE.getLogger();
    private final @NotNull DataSavingManager dataSavingManager;
    private final @NotNull Gson gson;
    private final @NotNull File file;
    private final @NotNull Type dataType;
    private T data;

    {
        this.scheduleSaving(this::queueSave);
    }

    public void queueSave() {
        dataSavingManager.queueSave(file.getPath() + " save", this::saveAction);
    }

    /**
     * Schedules the saving of the object. Can look something like this:
     *
     * <pre>{@code
     * taskScheduler.schedule(Tasks.timerAsync(PRToolkit.INSTANCE, 20 * 300, 20 * 300, saveAction));
     * }</pre>
     * <p>
     * It's important that the tasks in scheduled using the plugin's task scheduler.
     *
     * @param saveAction
     *            The action to save the object.
     */
    public void scheduleSaving(final @NotNull Runnable saveAction) {

    }

    /**
     * Reloads the object from the file.
     *
     * @param createDefault
     *            Whether to create a default file from resources if the file does
     *            not exist.
     * @see #loadAction(boolean)
     */
    public void reload(boolean createDefault) {
        this.loadAction(createDefault);
    }

    /**
     * Saves the object. to the file. If the file does not exist, this method should
     * create the parent directories.
     *
     * @return true if the object. was saved successfully.
     * @implNote Can be overridden to provide custom saving behavior.
     */
    public boolean saveAction() {
        if (!file.exists())
            file.getParentFile()
                    .mkdirs();

        try (final FileWriter writer = new FileWriter(file)) {
            gson.toJson(this.getSaveObject(), this.dataType, writer);
            return true;
        } catch (final IOException err) {
            logger.log(Level.SEVERE, "Failed to save " + file.getPath(), err);
            return false;
        }
    }

    /**
     * Loads the object from the file. If the file does not exist, this method
     * should return true.
     *
     * @param createDefault
     *            Whether to create a default file from resources if the file does
     *            not exist.
     * @return true if the file does not exist or the object was loaded
     *         successfully.
     * @implNote Can be overridden to provide custom loading behavior.
     */
    public boolean loadAction(boolean createDefault) {
        if (!file.exists()) {
            if (createDefault)
                fileLoader.loadSingleFile(file);
            else
                return true;
        }

        try (final FileReader reader = new FileReader(file)) {
            final Object object = gson.fromJson(reader, this.dataType);
            if (object != null)
                this.loadSetAction(object);
            return true;
        } catch (final IOException err) {
            logger.log(Level.SEVERE, "Failed to load " + file.getPath(), err);
            return false;
        }
    }

    public void set(@NotNull T dataToSet) {
        this.data = dataToSet;
    }

    /**
     * @return The object to save in {@link #saveAction()}. Should be the same as
     *         the object type provided in the constructor.
     * @implNote By default, this method returns the object.
     */
    public @NotNull Object getSaveObject() {
        return this.data;
    }

    /**
     * Sets the object from the object loaded from the file. Should be the same as
     * the object type provided in the constructor.
     *
     * @param object
     *            The object to load the object from.
     * @implNote By default, this method casts the object to the object type defined
     *           in the constructor.
     */
    public void loadSetAction(@NotNull Object object) {
        this.set((T) object);
    }
}
