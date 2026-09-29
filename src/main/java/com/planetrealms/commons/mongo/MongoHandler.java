package com.planetrealms.commons.mongo;

import com.mongodb.ConnectionString;
import com.mongodb.Function;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import dev.morphia.Datastore;
import dev.morphia.Morphia;
import dev.morphia.annotations.Entity;
import dev.morphia.config.ManualMorphiaConfig;
import dev.morphia.config.MorphiaConfig;
import lombok.experimental.UtilityClass;
import org.bson.UuidRepresentation;
import org.bson.codecs.configuration.CodecRegistries;
import org.bson.codecs.configuration.CodecRegistry;
import org.bson.codecs.pojo.Conventions;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.reflections.Reflections;
import org.reflections.scanners.Scanners;
import org.reflections.util.ClasspathHelper;
import org.reflections.util.ConfigurationBuilder;

import java.util.List;

/**
 * Utility class for handling MongoDB connections and Morphia datastore
 * initialization. Provides methods to create a MongoDB client and configure
 * Morphia with custom codecs.
 */
@UtilityClass
public class MongoHandler {

    public static @NotNull CodecRegistry getCodecRegistry(
            @Nullable Function<@NotNull CodecRegistry, @NotNull CodecRegistry> customRegistryFunction) {
        final CodecRegistry registry = MongoClientSettings.getDefaultCodecRegistry();

        // needs to be after custom registries, otherwise it will try first the pojo
        // codec instead of the custom one
        final CodecRegistry pojoCodecRegistry = CodecRegistries.fromProviders(
                PojoCodecProvider.builder()
                        .conventions(Conventions.DEFAULT_CONVENTIONS)
                        .automatic(true)
                        .build());

        if (customRegistryFunction != null) {
            final CodecRegistry customRegistry = customRegistryFunction.apply(registry);
            return CodecRegistries.fromRegistries(
                    customRegistry,
                    registry,
                    pojoCodecRegistry);
        } else {
            return CodecRegistries.fromRegistries(
                    registry,
                    pojoCodecRegistry);
        }
    }

    /**
     * Initializes a MongoDB client and Morphia datastore based on the provided
     * parameters. It supports both URI-based and individual property-based
     * connections.
     *
     * @param uri
     *            Optional MongoDB connection URI. If provided and not empty, it
     *            will be used to establish the connection. Otherwise, individual
     *            properties will be used.
     * @param host
     *            MongoDB host address (used if URI is not provided)
     * @param port
     *            MongoDB port number (used if URI is not provided)
     * @param username
     *            MongoDB username (used if URI is not provided)
     * @param password
     *            MongoDB password (used if URI is not provided)
     * @param authDb
     *            MongoDB authentication database (used if URI is not provided)
     * @param databaseName
     *            Name of the MongoDB database to connect to
     * @param packages
     *            List of package names to scan for Morphia entities. Does this
     *            recursively, so subpackages will also be scanned.
     * @param classLoader
     *            ClassLoader to use for scanning packages and loading classes. This
     *            is important for environments with custom class loading (e.g.,
     *            plugins).
     * @param customCodecRegistry
     *            Optional function to provide a custom CodecRegistry. If null, only
     *            the default registry and PojoCodecProvider will be used.
     * @return Initialized Morphia Datastore connected to the specified MongoDB
     *         instance and configured with the provided settings.
     */
    public static @NotNull Datastore initMongoDBAndMorphia(
            @Nullable String uri,
            @NotNull String host,
            int port,
            @NotNull String username,
            @NotNull String password,
            @NotNull String authDb,
            @NotNull String databaseName,
            @NotNull List<String> packages,
            @NotNull ClassLoader classLoader,
            @NotNull CodecRegistry customCodecRegistry) {
        ConnectionString connectionString;
        if (uri != null && !uri.isEmpty()) {
            // Use URI to connect
            connectionString = new ConnectionString(uri);
        } else {
            // Use individual properties to connect
            final String connectionStr = String.format(
                    "mongodb://%s:%s@%s:%d/?authSource=%s",
                    username, password, host, port, authDb);

            connectionString = new ConnectionString(connectionStr);
        }

        final MongoClientSettings clientSettings = MongoClientSettings.builder()
                .applyConnectionString(connectionString)
                .uuidRepresentation(UuidRepresentation.STANDARD)
                .codecRegistry(customCodecRegistry)
                .build();

        final MongoClient mongoClient = MongoClients.create(clientSettings);

        final MorphiaConfig config = ManualMorphiaConfig.configure()
                .uuidRepresentation(UuidRepresentation.STANDARD)
                .discriminatorKey("") // Removes discriminator keys
                .storeEmpties(true)
                .storeNulls(true)
                .database(databaseName)
                .applyIndexes(true);

        final Datastore datastore = Morphia.createDatastore(mongoClient, config, classLoader);
        for (String pkg : packages) {
            final Reflections reflections = new Reflections(
                    new ConfigurationBuilder()
                            .setUrls(ClasspathHelper.forPackage(pkg, classLoader))
                            .setClassLoaders(new ClassLoader[]{classLoader})
                            .setScanners(Scanners.TypesAnnotated));

            datastore.getMapper()
                    .map(List.copyOf(reflections.getTypesAnnotatedWith(Entity.class)));
        }

        datastore.ensureIndexes();
        return datastore;
    }
}
