package com.mnf;

import java.io.IOException;

/** Supplies a fresh schema resource (e.g., InputStream, String, bytes). */
@FunctionalInterface
public interface SchemaSource<T> {
    /** Open and return a new instance of the resource. Caller closes it if needed. */
    T open() throws IOException;
}
