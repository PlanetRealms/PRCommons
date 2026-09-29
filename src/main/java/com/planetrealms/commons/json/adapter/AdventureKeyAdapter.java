package com.planetrealms.commons.json.adapter;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import net.kyori.adventure.key.Key;

import java.lang.reflect.Type;

public class AdventureKeyAdapter implements JsonSerializer<Key>, JsonDeserializer<Key> {
    @Override
    public JsonElement serialize(Key key, Type type, JsonSerializationContext context) {
        return new JsonPrimitive(key.asString());
    }

    @Override
    public Key deserialize(JsonElement json, Type type, JsonDeserializationContext context) throws JsonParseException {
        return Key.key(json.getAsString());
    }
}
