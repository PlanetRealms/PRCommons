package gg.mylittleplanet.commons.data;

import com.google.gson.Gson;
import gg.mylittleplanet.commons.MLPCommons;
import gg.mylittleplanet.commons.file.FileLoader;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * A data map manager with saving capabilities.
 * This class provides methods to save and load a map to a file.
 *
 * @param <K> The key type of the map.
 * @param <V> The value type of the map.
 */
@RequiredArgsConstructor
@Getter
public abstract class SavingDataFilesMapManager<K, V> extends DataMapManager<K, V> {
    private final @NotNull FileLoader fileLoader;
    private final @NotNull Logger logger = MLPCommons.INSTANCE.getLogger();
    private final @NotNull DataSavingManager dataSavingManager;
    private final @NotNull Gson gson;
    private final @NotNull File file;
    private final @NotNull Collection<@NotNull String> defaultFiles;
    private final boolean forceDefaults;
    private final @NotNull Map<@NotNull K, @NotNull File> nameToFileMap = new HashMap<>();

    {
        this.scheduleSaving(this::queueSave);
    }

    /**
     * Constructs a new SavingDataFilesMapManager.
     *
     * @param fileLoader        The file loader to use for loading files.
     * @param mapType           The type of the map to manage.
     * @param dataSavingManager The data saving manager to use for scheduling saves.
     * @param gson              The Gson instance to use for serialization.
     * @param file              The file or directory to save/load the map to/from.
     * @param defaultFiles      A collection of default file names to load if the directory does not exist.
     * @param forceDefaults     Whether to create the defaults even though the directory exists and just the file is missing.
     */
    public SavingDataFilesMapManager(@NotNull FileLoader fileLoader,
                                     @NotNull Map<K, V> mapType,
                                     @NotNull DataSavingManager dataSavingManager,
                                     @NotNull Gson gson,
                                     @NotNull File file,
                                     @NotNull Collection<@NotNull String> defaultFiles,
                                     boolean forceDefaults) {
        super(mapType);
        this.fileLoader = fileLoader;
        this.dataSavingManager = dataSavingManager;
        this.gson = gson;
        this.file = file;
        this.defaultFiles = defaultFiles;
        this.forceDefaults = forceDefaults;
    }

    public void queueSave() {
        dataSavingManager.queueSave(file.getPath() + " save", this::saveAction);
    }

    /**
     * Schedules the saving of the map.
     * Can look something like this:
     * <pre>{@code
     *         taskScheduler.schedule(Tasks.timerAsync(MLPToolkit.INSTANCE, 20 * 300, 20 * 300, saveAction));
     *         }</pre>
     * <p>
     * It's important that the tasks in scheduled using the plugin's task scheduler.
     *
     * @param saveAction The action to save the map.
     */
    public void scheduleSaving(final @NotNull Runnable saveAction) {

    }

    /**
     * Reloads the map from the file.
     * This method clears the map before loading it.
     *
     * @see #loadFilesAction()
     */
    public void reload() {
        this.clear();
        this.loadFilesAction();
    }

    /**
     * Saves the map to the appropriate files.
     * Should return true if the save was successful.
     *
     * @return true if the save was successful.
     * @implNote This method assumes that the value type can be serialized to JSON.
     * Can be overridden to provide custom saving behavior.
     * @see #saveAction(K)
     */
    public boolean saveAction() {
        final File folder = this.getFile();
        if (!folder.exists())
            folder.mkdirs();

        for (Map.Entry<K, V> entry : this.getMap().entrySet()) {
            final K key = entry.getKey();
            final V value = entry.getValue();
            final File file = this.nameToFileMap.getOrDefault(
                    key,
                    new File(folder, this.getKeyToFileName(key) + ".json")
            );

            try (FileWriter writer = new FileWriter(file)) {
                this.getGson().toJson(this.getSaveObject(value), writer);
            } catch (IOException e) {
                this.logger.log(Level.SEVERE, "Failed to save " + file.getPath(), e);
                return false;
            }
        }

        return true;
    }

    /**
     * Saves the map to the appropriate files.
     * Should return true if the save was successful.
     *
     * @param key The key to save.
     * @return true if the save was successful.
     * @implNote This method assumes that the value type can be serialized to JSON.
     * Can be overridden to provide custom saving behavior.
     */
    public boolean saveAction(@NotNull K key) {
        final File folder = this.getFile();
        if (!folder.exists())
            folder.mkdirs();

        final File file = this.nameToFileMap.getOrDefault(
                key,
                new File(folder, this.getKeyToFileName(key) + ".json")
        );

        try (FileWriter writer = new FileWriter(file)) {
            final V value = this.getMap().get(key);
            this.getGson().toJson(this.getSaveObject(value), writer);
        } catch (IOException e) {
            this.logger.log(Level.SEVERE, "Failed to save " + file.getPath(), e);
            return false;
        }

        return true;
    }

    /**
     * Loads multiple files from a directory into the map.
     * Each file should be named as the key and contain the value in JSON format.
     * If the directory does not exist, it should be created.
     *
     * @return true if the directory does not exist or the files were loaded successfully.
     * @implNote This method assumes that the value type can be deserialized from JSON.
     * Can be overridden to provide custom loading behavior.
     */
    public boolean loadFilesAction() {
        final File folder = this.getFile();
        if (!folder.exists() || this.isForceDefaults()) {
            folder.mkdirs();
            defaultFiles.forEach(fileName ->
                    fileLoader.loadSingleFile(new File(folder, fileName))
            );
        }

        // only json files
        try (Stream<Path> stream = Files.walk(folder.toPath())) {
            stream.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .map(Path::toFile)
                    .filter(file -> !file.isDirectory()) // secondary check to make sure it's not a directory
                    .forEach(file -> {
                        try {
                            final K name = this.getFileNameToKey(file.getName().replace(".json", ""));
                            if (this.has(name)) {
                                this.logger.log(Level.SEVERE, "Duplicate file name found. The following path will not get loaded: " + file.getPath());
                                return;
                            }

                            try (FileReader reader = new FileReader(file)) {
                                final Type type = this.getTypeFromFileName(file.getName());
                                final V value = this.getGson().fromJson(reader, type);

                                if (value == null) return;

                                this.add(name, value);
                                this.nameToFileMap.put(name, file);
                            }
                        } catch (Exception e) {
                            this.logger.log(Level.SEVERE, "Failed to load " + file.getPath(), e);
                        }
                    });
        } catch (IOException e) {
            this.logger.log(Level.SEVERE, "Failed to load file paths", e);
        }

        return true;
    }

    /**
     * @return The object to save in {@link #saveAction()}.
     * Should be the same as the map type provided in the constructor.
     * @implNote By default, this method returns the map.
     */
    public @NotNull Object getSaveObject(V value) {
        return value;
    }

    /**
     * Converts a file name to a key.
     * By default, this method assumes that the key is a string.
     *
     * @param fileName The file name to convert.
     * @return The key corresponding to the file name.
     */
    public @NotNull K getFileNameToKey(@NotNull String fileName) {
        return (K) fileName;
    }

    /**
     * Converts a key to a file name.
     * By default, this method assumes that the key is a string.
     *
     * @param key The key to convert.
     * @return The file name corresponding to the key.
     */
    public @NotNull String getKeyToFileName(@NotNull K key) {
        return (String) key;
    }

    /**
     * Get the type of the file.
     *
     * @param key String key
     * @return Type of the file
     */
    public abstract @NotNull Type getTypeFromFileName(@NotNull String key);
}
