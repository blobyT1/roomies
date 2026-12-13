package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

class WeatherCacheTests {
    private final WeatherCache<String, Integer> cache = new WeatherCache<>(2);

    @Test
    void evictsLeastRecentlyUsedEntryAtCapacity() {
        assertEquals(1, load("one", () -> 1));
        assertEquals(2, load("two", () -> 2));
        assertEquals(1, load("one", () -> fail("Expected cached value")));
        assertEquals(3, load("three", () -> 3));
        assertEquals(4, load("two", () -> 4));
    }

    @Test
    void concurrentReadsShareOneInFlightRequest() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var callers = new CountDownLatch(4);
        var requests = new AtomicInteger();
        Supplier<Integer> provider = () -> {
            requests.incrementAndGet();
            started.countDown();
            await(release);
            return 42;
        };

        try (var threads = Executors.newFixedThreadPool(5)) {
            var initial = threads.submit(() -> load("same", provider));
            try {
                await(started);
                var concurrent = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
                for (int i = 0; i < 4; i++) {
                    concurrent.add(threads.submit(() -> {
                        callers.countDown();
                        return load("same", provider);
                    }));
                }
                await(callers);
                release.countDown();
                assertEquals(42, initial.get(5, TimeUnit.SECONDS));
                for (var caller : concurrent) assertEquals(42, caller.get(5, TimeUnit.SECONDS));
                assertEquals(1, requests.get());
            } finally {
                release.countDown();
            }
        }
    }

    private Integer load(String key, Supplier<Integer> supplier) {
        return cache.get(key, Clock.systemUTC(), Duration.ofDays(1), value -> true, supplier);
    }

    private void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            fail(failure);
        }
    }
}
