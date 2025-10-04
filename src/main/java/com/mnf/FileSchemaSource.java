package com.mnf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/** A SchemaSource backed by a local file. */
public record FileSchemaSource(Path path, SchemaFormatEnum format)
        implements SchemaSource<InputStream> {

    public FileSchemaSource {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(format, "format"); // kept for diagnostics / consistency
    }

    @Override
    public InputStream open() throws IOException {
        if (!Files.exists(path)) {
            throw new IOException("Schema file does not exist: " + path.toAbsolutePath());
        }
        return Files.newInputStream(path);
    }

    public Path getPath() { return path; } // optional convenience
}
