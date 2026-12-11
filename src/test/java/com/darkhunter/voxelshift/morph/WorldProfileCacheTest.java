package com.darkhunter.voxelshift.morph;

import org.junit.jupiter.api.Test;

import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class WorldProfileCacheTest {
    @Test
    void aWarmProfileNeedsOneSampleAcrossRecurringLookups() {
        var samples = new AtomicInteger();
        var cache = new WorldProfileCache<Object, String, Object>((world, key) -> {
            samples.incrementAndGet();
            return new Object();
        });
        Object world = new Object();
        Object profile = cache.get(world, "creeper");
        // A frame and a tick can both request the same installed creature profile.
        for (int access = 0; access < 100_000; access++) {
            assertSame(profile, cache.get(world, "creeper"));
        }
        assertEquals(1, samples.get());
    }

    @Test
    void failuresAreCachedForEachWorldAndCanBeRetriedAfterUnload() {
        var samples = new AtomicInteger();
        var cache = new WorldProfileCache<String, String, Object>((world, key) -> {
            samples.incrementAndGet();
            return null;
        });
        String client = new String("overworld");
        String server = new String("overworld");
        assertNull(cache.get(client, "unavailable"));
        assertNull(cache.get(client, "unavailable"));
        assertNull(cache.get(server, "unavailable"));
        assertEquals(2, samples.get());
        cache.unload(client);
        assertNull(cache.get(client, "unavailable"));
        assertNull(cache.get(server, "unavailable"));
        assertEquals(3, samples.get());
    }

    @Test
    void concurrentRequestsForOneWorldDoNotRepeatSampling() throws Exception {
        var samples = new AtomicInteger();
        var cache = new WorldProfileCache<Object, String, Integer>((world, key) -> samples.incrementAndGet());
        var world = new Object();
        try (var pool = Executors.newFixedThreadPool(4)) {
            var requests = IntStream.range(0, 64)
                    .<java.util.concurrent.Callable<Integer>>mapToObj(index -> () -> cache.get(world, "bat"))
                    .toList();
            for (var result : pool.invokeAll(requests)) {
                assertEquals(1, result.get());
            }
        }
        assertEquals(1, samples.get());
    }
}
