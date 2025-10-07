package com.mnf.schemaCache;

import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SchemaCache<K, V> {
    private final int maxEntries;
    private final Map<K, V> map;

    public SchemaCache(int maxEntries) {
        this.maxEntries = Math.max(16, maxEntries);
        this.map = new LinkedHashMap<>(this.maxEntries, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > SchemaCache.this.maxEntries;
            }
        };
    }

    public synchronized V get(K key) {
        return map.get(key);
    }

    public synchronized void put(K key, V value) {
        map.put(key, value);
    }

    public synchronized void clear() {
        map.clear();
    }

    /**
     * SHA-256 of stream bytes; the stream is fully consumed then closed.
     */
    public static String sha256Of(InputStream in) {
        try (in; var din = new DigestInputStream(in, MessageDigest.getInstance("SHA-256"))) {
            byte[] buf = new byte[8192];
            while (din.read(buf) != -1) {
            }
            byte[] hash = din.getMessageDigest().digest();
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Failed to hash schema stream", e);
        }
    }
}
