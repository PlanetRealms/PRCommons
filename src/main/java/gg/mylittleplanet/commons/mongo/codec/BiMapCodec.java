package gg.mylittleplanet.commons.mongo.codec;

import com.google.common.collect.BiMap;
import org.bson.BsonReader;
import org.bson.BsonType;
import org.bson.BsonWriter;
import org.bson.codecs.Codec;
import org.bson.codecs.DecoderContext;
import org.bson.codecs.EncoderContext;
import org.bson.codecs.configuration.CodecRegistry;

import java.util.function.Supplier;

public class BiMapCodec<K, V> implements Codec<BiMap<K, V>> {
    private final CodecRegistry registry;
    private final Class<K> keyClass;
    private final Class<V> valueClass;
    private final Supplier<BiMap<K, V>> biMapSupplier;

    public BiMapCodec(CodecRegistry registry, Class<K> keyClass, Class<V> valueClass, Supplier<BiMap<K, V>> biMapSupplier) {
        this.registry = registry;
        this.keyClass = keyClass;
        this.valueClass = valueClass;
        this.biMapSupplier = biMapSupplier;
    }

    @Override
    public void encode(final BsonWriter writer, final BiMap<K, V> biMap, final EncoderContext encoderContext) {
        writer.writeStartDocument();
        
        writer.writeStartArray("entries");
        for (K key : biMap.keySet()) {
            writer.writeStartDocument();
            
            writer.writeName("key");
            Codec<K> keyCodec = registry.get(keyClass);
            encoderContext.encodeWithChildContext(keyCodec, writer, key);
            
            writer.writeName("value");
            Codec<V> valueCodec = registry.get(valueClass);
            encoderContext.encodeWithChildContext(valueCodec, writer, biMap.get(key));
            
            writer.writeEndDocument();
        }
        writer.writeEndArray();
        
        writer.writeEndDocument();
    }

    @Override
    public BiMap<K, V> decode(final BsonReader reader, final DecoderContext decoderContext) {
        BiMap<K, V> biMap = biMapSupplier.get();
        
        reader.readStartDocument();
        
        reader.readName("entries");
        reader.readStartArray();
        
        Codec<K> keyCodec = registry.get(keyClass);
        Codec<V> valueCodec = registry.get(valueClass);
        
        while (reader.readBsonType() != BsonType.END_OF_DOCUMENT) {
            reader.readStartDocument();
            
            reader.readName("key");
            K key = decoderContext.decodeWithChildContext(keyCodec, reader);
            
            reader.readName("value");
            V value = decoderContext.decodeWithChildContext(valueCodec, reader);
            
            reader.readEndDocument();
            
            biMap.put(key, value);
        }
        
        reader.readEndArray();
        reader.readEndDocument();
        
        return biMap;
    }

    @Override
    public Class<BiMap<K, V>> getEncoderClass() {
        @SuppressWarnings("unchecked")
        Class<BiMap<K, V>> clazz = (Class<BiMap<K, V>>) (Class<?>) BiMap.class;
        return clazz;
    }
}