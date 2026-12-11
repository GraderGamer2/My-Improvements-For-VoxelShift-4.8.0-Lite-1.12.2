package com.darkhunter.voxelshift.morph;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

final class WorldProfileCache<W, K, V> {
    private final Map<W, Map<K, Optional<V>>> worlds = new IdentityHashMap<>();
    private final BiFunction<W, K, V> sampler;

    WorldProfileCache(BiFunction<W, K, V> sampler) {
        this.sampler = sampler;
    }

    V get(W world, K key) {
        Map<K, Optional<V>> profiles;
        synchronized (worlds) {
            profiles = worlds.computeIfAbsent(world, ignored -> new ConcurrentHashMap<>());
        }
        Optional<V> profile = profiles.get(key);
        if (profile == null) {
            profile = profiles.computeIfAbsent(key, id -> Optional.ofNullable(sampler.apply(world, id)));
        }
        return profile.orElse(null);
    }

    void unload(W world) {
        synchronized (worlds) {
            worlds.remove(world);
        }
    }
}
