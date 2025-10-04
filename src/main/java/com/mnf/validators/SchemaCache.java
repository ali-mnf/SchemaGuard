package com.mnf.validators;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class SchemaCache {

    private SchemaCache() {}
    private static final ConcurrentHashMap<String, Object> CACHE = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public static <T> T get(String key, Supplier<T> loader) {
        return (T) CACHE.computeIfAbsent(key, k -> loader.get());
    }

    public static void invalidate(String prefix) {
        CACHE.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public static void clear() {
        CACHE.clear();
    }
}
