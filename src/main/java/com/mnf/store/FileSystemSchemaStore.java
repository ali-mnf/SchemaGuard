package com.mnf.store;

import com.mnf.SchemaFormatEnum;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;

public class FileSystemSchemaStore implements SchemaStore {

    private final Path schemaRoot;

    public FileSystemSchemaStore(Path schemaRoot) {
        this.schemaRoot = Objects.requireNonNull(schemaRoot, "schemaRoot");
    }

    @Override public Path root() { return schemaRoot; }

    private static String dir(SchemaFormatEnum f) {
        return switch (f) { case JSON_SCHEMA -> "json"; case AVRO -> "avro"; case PROTOBUF -> "proto"; };
    }
    private static String ext(SchemaFormatEnum f) {
        return switch (f) { case JSON_SCHEMA -> "json"; case AVRO -> "avsc"; case PROTOBUF -> "desc"; };
    }

    @Override
    public Path writeSnapshot(String topic, SchemaFormatEnum format, int version, Path sourcePath) {
        try {
            Path dir = schemaRoot.resolve(dir(format));
            Files.createDirectories(dir);
            Path dest = snapshotPath(topic, format, version);
            Path tmp  = dir.resolve(dest.getFileName().toString() + ".tmp");

            Files.copy(sourcePath, tmp, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(tmp, dest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
            }
            return dest;
        } catch (IOException e) {
            throw new RuntimeException("Failed to write snapshot: " + topic + "/" + format + "@" + version, e);
        }
    }

    @Override
    public Path snapshotPath(String topic, SchemaFormatEnum format, int version) {
        return schemaRoot.resolve(dir(format)).resolve(topic + "-v" + version + "." + ext(format));
    }

    @Override
    public Optional<Path> latestSnapshotPath(String topic, SchemaFormatEnum format) {
        var list = listSnapshots(topic, format);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    @Override
    public List<Path> listSnapshots(String topic, SchemaFormatEnum format) {
        Path dir = schemaRoot.resolve(dir(format));
        if (!Files.isDirectory(dir)) return List.of();
        String prefix = topic + "-v";
        String suffix = "." + ext(format);

        try (var s = Files.list(dir)) {
            return s.filter(p -> {
                        var fn = p.getFileName().toString();
                        return fn.startsWith(prefix) && fn.endsWith(suffix);
                    })
                    .sorted((a, b) -> Integer.compare(parseVer(b), parseVer(a))) // newest first
                    .toList();
        } catch (IOException e) {
            throw new RuntimeException("Failed to list snapshots in " + dir, e);
        }
    }

    @Override
    public InputStream openSnapshot(String topic, SchemaFormatEnum format, int version) {
        try {
            return Files.newInputStream(snapshotPath(topic, format, version));
        } catch (IOException e) {
            throw new RuntimeException("Failed to open snapshot " + topic + "@" + version + " (" + format + ")", e);
        }
    }

    private static int parseVer(Path p) {
        String fn = p.getFileName().toString();
        int vIdx = fn.lastIndexOf("-v");
        int dot  = fn.lastIndexOf('.');
        if (vIdx < 0 || dot < 0 || vIdx >= dot) return 0;
        try { return Integer.parseInt(fn.substring(vIdx + 2, dot)); } catch (NumberFormatException e) { return 0; }
    }
}
