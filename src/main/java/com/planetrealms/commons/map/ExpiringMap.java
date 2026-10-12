package com.planetrealms.commons.map;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

@RequiredArgsConstructor
public class ExpiringMap<K, V> {
    private final Map<K, CacheEntry<V>> map = new HashMap<>();
    private final long defaultTimeToLive;

    private static class CacheEntry<V> {
        @NotNull V value;
        long expiryTime;

        CacheEntry(@NotNull V value, long expiryTime) {
            this.value = value;
            this.expiryTime = expiryTime;
        }
    }

    private void cleanup() {
        final long now = System.currentTimeMillis();
        this.map.values()
            .removeIf(value ->
                value.expiryTime < now
            );
    }

    public void add(@NotNull K key, @NotNull V value, long timeToLive) {
        this.cleanup();
        final long expiry = System.currentTimeMillis() + timeToLive;

        this.map.put(key, new CacheEntry<>(value, expiry));
    }

    public void add(@NotNull K key, @NotNull V value) {
        this.add(key, value, this.defaultTimeToLive);
    }

    public @Nullable V get(@NotNull K key) {
        this.cleanup();

        final CacheEntry<V> entry = this.map.get(key);
        if (entry == null)
            return null;

        if (entry.expiryTime < System.currentTimeMillis()) {
            this.map.remove(key);
            return null;
        }

        return entry.value;
    }

    public boolean has(@NotNull K key) {
        this.cleanup();
        return this.map.containsKey(key);
    }

    public @Nullable V remove(@NotNull K key) {
        this.cleanup();

        final CacheEntry<V> entry = this.map.remove(key);
        if (entry != null)
            return entry.value;

        return null;
    }

    public void clear() {
        this.map.clear();
    }
}
