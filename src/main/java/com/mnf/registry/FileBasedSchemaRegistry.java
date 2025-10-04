package com.mnf.registry;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import com.mnf.validators.CompatibilityChecker;
import com.mnf.validators.ValidationResult;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A file-based schema registry.
 * Stores schema versions under schema/{json,avro,proto} and tracks metadata in data/schema-registry.json.
 */
public class FileBasedSchemaRegistry implements  SchemaRegistry{

    public static final class TopicMeta {
        public int version;
        public String checksum;
        public SchemaFormatEnum format;

        public TopicMeta() {}

        public TopicMeta(int version, String checksum, SchemaFormatEnum format) {
            this.version = version;
            this.checksum = checksum;
            this.format = format;
        }

        @Override
        public String toString() {
            return "TopicMeta{v=" + version + ", checksum=" + checksum + ", format=" + format + "}";
        }
    }

    private final Map<String, TopicMeta> topics = new ConcurrentHashMap<>();

    private final Path dataDir;
    private final Path registryFile;
    private final Path schemaRoot; // schema/{json,avro,proto}
    private final ObjectMapper mapper = new ObjectMapper();
    private final CompatibilityChecker checker; // nullable

    /** Default layout: data/ + schema/ */
    public FileBasedSchemaRegistry() {
        this(null, Paths.get("data"), Paths.get("schema"));
    }

    /** Constructor with custom dirs (handy for tests / monorepos). */
    public FileBasedSchemaRegistry(CompatibilityChecker checker, Path dataDir, Path schemaRoot) {
        this.checker = checker;
        this.dataDir = Objects.requireNonNull(dataDir, "dataDir");
        this.schemaRoot = Objects.requireNonNull(schemaRoot, "schemaRoot");
        this.registryFile = dataDir.resolve("schema-registry.json");
        try {
            Files.createDirectories(this.dataDir);
            Files.createDirectories(this.schemaRoot.resolve("json"));
            Files.createDirectories(this.schemaRoot.resolve("avro"));
            Files.createDirectories(this.schemaRoot.resolve("proto"));
        } catch (IOException e) {
            throw new RuntimeException("Failed creating schema directories", e);
        }
        loadRegistry();
    }

    /** Overloaded constructor: skip checker (tests or quick usage). */
    public FileBasedSchemaRegistry(Path dataDir, Path schemaRoot) {
        this(null, dataDir, schemaRoot);
    }

    @Override
    public int registerSchema(String topic, SchemaHandle<?> handle, Path schemaPath) {
        Objects.requireNonNull(handle, "handle");
        return registerSchema(topic, handle.format(), schemaPath);
    }

    /** Register (or bump) schema for (topic,format); returns new/current version. */
    public int registerSchema(String topic, SchemaFormatEnum format, Path schemaPath) {
        Objects.requireNonNull(topic, "topic");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(schemaPath, "schemaPath");

        if (!Files.exists(schemaPath)) {
            throw new IllegalArgumentException("Schema file does not exist: " + schemaPath.toAbsolutePath());
        }
        if (!Files.isReadable(schemaPath)) {
            throw new IllegalArgumentException("Schema file not readable: " + schemaPath.toAbsolutePath());
        }

        final String k = key(topic, format);
        final String newChecksum = sha256(schemaPath);

        synchronized (topics) {
            TopicMeta meta = topics.get(k);

            if (meta != null && newChecksum.equals(meta.checksum)) {
                System.out.println("ℹ️ Schema unchanged for '" + topic + "' (" + format + "). Keeping v" + meta.version);
                return meta.version;
            }

            // Run compatibility check against previous snapshot, if any
            if (meta != null) {
                Path prev = snapshotPath(topic, format, meta.version);
                ensureCompatible(prev, schemaPath, format);
            }

            final int newVersion = (meta == null ? 1 : meta.version + 1);
            topics.put(k, new TopicMeta(newVersion, newChecksum, format));

            final String ext = switch (format) {
                case JSON_SCHEMA -> "json";
                case AVRO        -> "avsc";
                case PROTOBUF    -> "desc";
            };
            final Path dest = schemaRoot.resolve(dirName(format)).resolve(topic + "-v" + newVersion + "." + ext);
            try {
                Files.createDirectories(dest.getParent());
                Files.copy(schemaPath, dest, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new RuntimeException("Failed saving schema snapshot " + dest, e);
            }

            saveRegistryAtomic();
            System.out.println("📌 Registered '" + topic + "' (" + format + ") as v" + newVersion);
            return newVersion;
        }
    }

    /** Current version for (topic,format) or 0 if unknown. */
    public int getSchemaVersion(String topic, SchemaFormatEnum format) {
        TopicMeta m = topics.get(key(topic, format));
        return m == null ? 0 : m.version;
    }

    /** Current checksum for (topic,format), or null if unknown. */
    public String getChecksum(String topic, SchemaFormatEnum format) {
        TopicMeta m = topics.get(key(topic, format));
        return m == null ? null : m.checksum;
    }

    /** vX helper. */
    public String currentVersionTag(String topic, SchemaFormatEnum format) {
        return "v" + getSchemaVersion(topic, format);
    }

    /** Where snapshots are stored. */
    public Path getSchemaRoot() { return schemaRoot; }

    /** Return snapshot path for a specific version. */
    public Path snapshotPath(String topic, SchemaFormatEnum format, int version) {
        final String ext = switch (format) {
            case JSON_SCHEMA -> "json";
            case AVRO        -> "avsc";
            case PROTOBUF    -> "desc";
        };
        return schemaRoot.resolve(dirName(format)).resolve(topic + "-v" + version + "." + ext);
    }

    /** List all snapshot paths for (topic,format), newest first. */
    public List<Path> listSnapshots(String topic, SchemaFormatEnum format) {
        final Path dir = schemaRoot.resolve(dirName(format));
        if (!Files.isDirectory(dir)) return List.of();
        final String prefix = topic + "-v";
        final String suffix = switch (format) {
            case JSON_SCHEMA -> ".json";
            case AVRO        -> ".avsc";
            case PROTOBUF    -> ".desc";
        };
        try {
            List<Path> out = new ArrayList<>();
            try (var s = Files.list(dir)) {
                s.filter(p -> {
                    String fn = p.getFileName().toString();
                    return fn.startsWith(prefix) && fn.endsWith(suffix);
                }).forEach(out::add);
            }
            out.sort(Comparator.<Path>comparingInt(p -> extractVersion(p.getFileName().toString()))
                    .reversed());
            return out;
        } catch (IOException e) {
            throw new RuntimeException("Failed to list snapshots in " + dir, e);
        }
    }

    // ---------- internals ----------

    private void ensureCompatible(Path previous, Path next, SchemaFormatEnum format) {
        if (checker == null) return;
        if (!Files.exists(previous)) return;
        ValidationResult res = checker.check(previous, next, format);
        if (!res.isValid()) {
            throw new IllegalStateException("Schema compatibility failed for " + format +
                    ":\n - " + String.join("\n - ", res.getErrors()));
        }
    }

    private static String dirName(SchemaFormatEnum format) {
        return switch (format) {
            case JSON_SCHEMA -> "json";
            case AVRO        -> "avro";
            case PROTOBUF    -> "proto";
        };
    }

    private void saveRegistryAtomic() {
        try {
            Files.createDirectories(dataDir);
            Path tmp = Files.createTempFile(dataDir, "schema-registry", ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), topics);
            try {
                Files.move(tmp, registryFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, registryFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to save registry " + registryFile, e);
        }
    }

    private void loadRegistry() {
        if (!Files.exists(registryFile)) return;
        try {
            Map<String, TopicMeta> loaded =
                    mapper.readValue(registryFile.toFile(), new TypeReference<Map<String, TopicMeta>>() {});
            topics.clear();
            topics.putAll(loaded);
            System.out.println("📂 Loaded schema registry from " + registryFile);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load registry " + registryFile, e);
        }
    }

    private static String sha256(Path path) {
        try (InputStream in = Files.newInputStream(path);
             DigestInputStream din = new DigestInputStream(in, MessageDigest.getInstance("SHA-256"))) {
            byte[] buf = new byte[8192];
            while (din.read(buf) != -1) { /* stream to digest */ }
            byte[] hash = din.getMessageDigest().digest();
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Failed to hash " + path, e);
        }
    }

    private static String key(String topic, SchemaFormatEnum fmt) {
        return topic + "|" + fmt.name();
    }

    private static int extractVersion(String filename) {
        int vIdx = filename.lastIndexOf("-v");
        int dot = filename.lastIndexOf('.');
        if (vIdx < 0 || dot < 0 || vIdx >= dot) return 0;
        try { return Integer.parseInt(filename.substring(vIdx + 2, dot)); }
        catch (NumberFormatException e) { return 0; }
    }
}
