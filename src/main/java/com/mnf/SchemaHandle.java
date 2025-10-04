package com.mnf;

import java.util.Objects;
import java.util.function.Function;

/** Schema handle = (id, format, source). */
public record SchemaHandle<T>(String id, SchemaFormatEnum format, SchemaSource<T> source) {

    public SchemaHandle {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(source, "source");
        // No coupling to source format; SchemaGuard enforces validator↔format match.
    }

    /** Open the underlying source (caller is responsible for closing if needed). */
    public T open() throws Exception {
        return source.open();
    }

    /** Open but wrap checked exceptions as RuntimeException (handy for caches/util code). */
    public T openUnchecked() {
        try {
            return source.open();
        } catch (Exception e) {
            throw new RuntimeException("Failed to open schema source for handle " + id + " (" + format + ")", e);
        }
    }

    /**
     * Open, apply a function, and auto-close if the opened resource is AutoCloseable.
     * This avoids leaking streams when T is an InputStream, Reader, etc.
     */
    @SuppressWarnings("unchecked")
    public <R> R withOpen(Function<? super T, ? extends R> fn) throws Exception {
        T t = source.open();
        if (t instanceof AutoCloseable ac) {
            try (ac) { return fn.apply(t); }
        } else {
            // Not closeable — just apply
            return fn.apply(t);
        }
    }

    /**
     * Cache key helper. Prefer passing the exact registry version tag (e.g. "v7")
     * or a checksum to ensure invalidation on schema changes.
     */
    public String cacheKey(String versionOrChecksum) {
        return (versionOrChecksum == null || versionOrChecksum.isBlank())
                ? format + ":" + id
                : format + ":" + id + ":" + versionOrChecksum;
    }
}
