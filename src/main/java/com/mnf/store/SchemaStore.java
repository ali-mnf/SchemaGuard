package com.mnf.store;

import com.mnf.SchemaFormatEnum;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** Responsible purely for reading/writing schema bytes. */
public interface SchemaStore {

    /** Persist a new immutable snapshot for (topic, format, version). */
    Path writeSnapshot(String topic, SchemaFormatEnum format, int version, Path sourcePath);

    /** Resolve snapshot path. */
    Path snapshotPath(String topic, SchemaFormatEnum format, int version);

    /** Return latest snapshot path, if any. */
    Optional<Path> latestSnapshotPath(String topic, SchemaFormatEnum format);

    /** List all snapshot paths, newest first. */
    List<Path> listSnapshots(String topic, SchemaFormatEnum format);

    /** Open a stream for a given snapshot. Caller closes it. */
    InputStream openSnapshot(String topic, SchemaFormatEnum format, int version);

    /** Root (if any). For file systems this is the base folder; DB impl can return null. */
    Path root();
}
