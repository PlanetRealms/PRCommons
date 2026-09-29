package com.planetrealms.commons.json;

import com.google.errorprone.annotations.ForOverride;
import com.google.gson.GsonBuilder;
import com.planetrealms.commons.json.adapter.AdventureKeyAdapter;
import com.planetrealms.commons.json.adapter.ComponentAdapter;
import com.planetrealms.commons.json.adapter.DateTimeFormatterAdapter;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.time.format.DateTimeFormatter;

/**
 * Utility class for creating and configuring a GsonBuilder with custom adapters
 * for various types. This class provides methods to create a new GsonBuilder
 * instance with specific serialization settings and registered type adapters
 */
public abstract class AbstractGsonFactory {

    /**
     * Creates a new GsonBuilder instance with custom serialization settings and
     * registered type adapters.
     *
     * @return A configured GsonBuilder instance.
     * @implNote Override and use super.newBuilder() to add more adapters.
     */
    @ForOverride
    public @NotNull GsonBuilder newBuilder() {
        return new GsonBuilder()
                .serializeNulls()
                .enableComplexMapKeySerialization()
                .registerTypeHierarchyAdapter(Component.class, new ComponentAdapter())
                .registerTypeAdapter(DateTimeFormatter.class, new DateTimeFormatterAdapter())
                .registerTypeHierarchyAdapter(Key.class, new AdventureKeyAdapter());
    }
}
