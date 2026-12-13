package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Predicate;
import java.util.function.Supplier;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class WeatherCache<K, V> {
    private final int capacity;
    private final Map<K, Entry<V>> entries = new LinkedHashMap<>(16, 0.75f, true);
    private final Map<K, CompletableFuture<V>> loading = new HashMap<>();

    V get(K key, Clock clock, Duration ttl, Predicate<V> stillCurrent, Supplier<V> loader) {
        CompletableFuture<V> pending;
        boolean load;
        synchronized (this) {
            Entry<V> cached = entries.get(key);
            if (cached != null && clock.instant().isBefore(cached.expiresAt()) && stillCurrent.test(cached.value())) {
                return cached.value();
            }
            entries.remove(key);
            pending = loading.get(key);
            load = pending == null;
            if (load) {
                if (loading.size() >= capacity) throw WeatherException.unavailable();
                pending = new CompletableFuture<>();
                loading.put(key, pending);
            }
        }
        if (!load) {
            try {
                return pending.join();
            } catch (CompletionException failure) {
                if (failure.getCause() instanceof RuntimeException cause) throw cause;
                throw failure;
            }
        }
        try {
            V value = loader.get();
            synchronized (this) {
                entries.put(key, new Entry<>(value, clock.instant().plus(ttl)));
                if (entries.size() > capacity) entries.remove(entries.keySet().iterator().next());
            }
            pending.complete(value);
            return value;
        } catch (RuntimeException | Error failure) {
            pending.completeExceptionally(failure);
            throw failure;
        } finally {
            synchronized (this) {
                loading.remove(key);
            }
        }
    }

    private record Entry<V>(V value, Instant expiresAt) {
    }
}
