package com.planetrealms.commons.file;

import com.planetrealms.commons.PRCommons;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

@RequiredArgsConstructor
@Getter
public class FileLoader {
    private final @NotNull File dataFolder;
    private final @NotNull ClassLoader classLoader;

    private final Logger logger = PRCommons.INSTANCE.getLogger();

    public @NotNull Map<String, File> loadFile(@NotNull String... filePaths) {
        Map<String, File> files = new HashMap<>();
        for (String filePath : filePaths) {
            Path configPath = dataFolder.toPath()
                    .resolve(filePath);
            if (!Files.exists(configPath))
                saveResource(filePath, false);
            files.put(filePath, configPath.toFile());
        }
        return files;
    }

    public @NotNull File loadSingleFile(@NotNull String dir, @NotNull String filePath) {
        String fullPath = dir + File.separator + filePath;
        return loadFile(fullPath).get(fullPath);
    }

    public @NotNull File loadSingleFile(@NotNull File file) {
        String relativePath = dataFolder.toPath()
                .relativize(file.toPath())
                .toString();
        return loadFile(relativePath).get(relativePath);
    }

    public @NotNull Map<String, File> loadFile(@NotNull String dir, @NotNull String[] filePaths) {
        String[] paths = Arrays.stream(filePaths)
                .map(path -> dir + File.separator + path)
                .toArray(String[]::new);
        return loadFile(paths);
    }

    public @NotNull Map<String, File> loadFile(@NotNull File... files) {
        Map<String, File> fileMap = new HashMap<>();
        Path dataFolderPath = dataFolder.toPath();
        for (File file : files) {
            Path relativePath = dataFolderPath.relativize(file.toPath());
            String path = relativePath.toString();
            if (!file.exists())
                saveResource(path, false);
            fileMap.put(path, file);
        }
        return fileMap;
    }

    public void saveResource(@NotNull String resourcePath, boolean replace) {
        if (resourcePath.isEmpty())
            throw new IllegalArgumentException("ResourcePath cannot be null or empty");

        resourcePath = resourcePath.replace('\\', '/');
        InputStream in = getResource(resourcePath);
        if (in == null)
            throw new IllegalArgumentException(
                    "The embedded resource '" + resourcePath + "' cannot be found in " + dataFolder);

        File outFile = new File(dataFolder, resourcePath);
        int lastIndex = resourcePath.lastIndexOf('/');
        File outDir = new File(dataFolder, resourcePath.substring(0, Math.max(lastIndex, 0)));

        if (!outDir.exists())
            outDir.mkdirs();

        try {
            if (!outFile.exists() || replace) {
                try (OutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[1024];
                    int len;
                    while ((len = in.read(buf)) > 0) {
                        out.write(buf, 0, len);
                    }
                }
                in.close();
            } else {
                logger.log(Level.WARNING,
                        "Could not save " + outFile.getName() + " to " + outFile + " because it already exists.");
            }
        } catch (IOException ex) {
            logger.log(Level.SEVERE, "Could not save " + outFile.getName() + " to " + outFile, ex);
        }
    }

    public @Nullable InputStream getResource(@NotNull String filename) {
        try {
            URL url = classLoader.getResource(filename);
            if (url == null)
                return null;

            URLConnection connection = url.openConnection();
            connection.setUseCaches(false);
            return connection.getInputStream();
        } catch (IOException ex) {
            return null;
        }
    }
}
