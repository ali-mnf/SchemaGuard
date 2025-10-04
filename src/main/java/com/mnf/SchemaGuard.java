package com.mnf;

import com.mnf.registry.SchemaRegistry;
import com.mnf.validators.SchemaValidatorSpi;
import com.mnf.validators.ValidationResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

/**
 * Guards a single topic with one schema + validator.
 * - Registry integration is optional.
 * - Works for JSON/Avro/Proto (validator provided via builder).
 */
public final class SchemaGuard<T> {

    private final String topic;
    private final SchemaHandle<T> schema;
    private final SchemaValidatorSpi<T> validator;

    private final SchemaRegistry registry;      // nullable
    private final Path registrySchemaPath;      // nullable

    private volatile int cachedVersion;         // 0 when no registry

    private SchemaGuard(Builder<T> b) {
        this.topic    = Objects.requireNonNull(b.topic,  "topic is required");
        this.schema   = Objects.requireNonNull(b.schema, "schema handle is required");
        this.validator= Objects.requireNonNull(b.validator, "validator is required");

        this.registry = b.registry;
        this.registrySchemaPath = b.registrySchemaPath;

        // Optionally register snapshot now if registry + path provided
        if (registry != null && registrySchemaPath != null) {
            registry.registerSchema(topic, schema.format(), registrySchemaPath);
            this.cachedVersion = registry.getSchemaVersion(topic, schema.format());
        } else if (registry != null) {
            this.cachedVersion = registry.getSchemaVersion(topic, schema.format());
        } else {
            this.cachedVersion = 0;
        }

        if (b.strictFormatCheck && validator.format() != schema.format()) {
            throw new IllegalArgumentException(
                    "Validator format " + validator.format() + " does not match schema handle format " + schema.format()
            );
        }
    }

    /** Validate a textual payload (UTF-8). */
    public ValidationResult validate(String textPayload) {
        byte[] bytes = (textPayload == null) ? new byte[0] : textPayload.getBytes(StandardCharsets.UTF_8);
        return validateBytes(bytes);
    }

    /** Validate a binary payload (Avro/Proto recommended; JSON works too). */
    public ValidationResult validateBytes(byte[] payload) {
        return validator.validate(payload, schema);
    }

    /** Batch: validate multiple UTF-8 payloads. Order is preserved. */
    public List<ValidationResult> validateBatchStrings(List<String> payloads) {
        if (payloads == null || payloads.isEmpty()) return List.of();
        List<ValidationResult> out = new ArrayList<>(payloads.size());
        for (String p : payloads) out.add(validate(p));
        return out;
    }

    /** Batch: validate multiple binary payloads. Order is preserved. */
    public List<ValidationResult> validateBatchBytes(List<byte[]> payloads) {
        if (payloads == null || payloads.isEmpty()) return List.of();
        List<ValidationResult> out = new ArrayList<>(payloads.size());
        for (byte[] p : payloads) out.add(validateBytes(p));
        return out;
    }

    /** Topic guarded by this instance. */
    public String topic() { return topic; }

    /** Convenience: schema format for this guard. */
    public SchemaFormatEnum format() { return schema.format(); }

    /** The schema handle id (e.g., fully qualified message name for Proto). */
    public String schemaId() { return schema.id(); }

    /** Current version from registry (or cached 0 if no registry). */
    public int currentVersion() {
        if (registry == null) return cachedVersion;
        this.cachedVersion = registry.getSchemaVersion(topic, schema.format());
        return cachedVersion;
    }

    /** Version tag like "v3" (or "v0" when no registry). */
    public String currentVersionTag() { return "v" + currentVersion(); }

    /** Expose the schema handle. */
    public SchemaHandle<T> handle() { return schema; }

    /** Optional registry reference. */
    public SchemaRegistry registry() { return registry; }

    /** Optional path used to register (snapshotted) schema. */
    public Path registrySchemaPath() { return registrySchemaPath; }

    /** Transport-agnostic metadata headers callers may attach to messages. */
    public Map<String, byte[]> metadataHeaders() {
        Map<String, byte[]> h = new LinkedHashMap<>();
        h.put("schemaguard-version", currentVersionTag().getBytes(StandardCharsets.UTF_8));
        h.put("schemaguard-format",  format().name().getBytes(StandardCharsets.UTF_8));
        h.put("schemaguard-id",      schemaId().getBytes(StandardCharsets.UTF_8));
        return h;
    }

    @Override public String toString() {
        return "SchemaGuard{topic='" + topic + "', schemaId='" + schemaId() +
                "', format=" + format() + ", version=" + currentVersion() + "}";
    }

    // -------------------- builder --------------------

    public static <U> Builder<U> builder() { return new Builder<>(); }

    public static final class Builder<T> {
        private String topic;
        private SchemaHandle<T> schema;
        private SchemaValidatorSpi<T> validator;

        private SchemaRegistry registry;     // optional
        private Path registrySchemaPath;     // optional
        private boolean strictFormatCheck = true;

        // Wildcard map so we can register validators for different T
        private final Map<SchemaFormatEnum, SchemaValidatorSpi<?>> validatorByFormat =
                new EnumMap<>(SchemaFormatEnum.class);

        public Builder<T> topic(String topic) {
            this.topic = topic; return this;
        }

        /** Provide a parsed schema handle (format + source). */
        public Builder<T> schemaHandle(SchemaHandle<T> handle) {
            this.schema = handle; return this;
        }

        /** Provide the validator explicitly. */
        public Builder<T> validator(SchemaValidatorSpi<T> validator) {
            this.validator = validator; return this;
        }

        /** Map formats to validators; used if {@link #validator} is not set. */
        public Builder<T> registerValidator(SchemaValidatorSpi<?> v) {
            validatorByFormat.put(v.format(), v); return this;
        }

        /** Optional: integrate with a persistent registry. */
        public Builder<T> registry(SchemaRegistry registry) {
            this.registry = registry; return this;
        }

        /**
         * Optional: if provided, builder will call
         * registry.registerSchema(topic, handle.format(), path) during build().
         */
        public Builder<T> registrySchemaPath(Path path) {
            this.registrySchemaPath = path; return this;
        }

        /** Disable format check (only if you know what you’re doing). */
        public Builder<T> lenient() { this.strictFormatCheck = false; return this; }

        @SuppressWarnings("unchecked")
        public SchemaGuard<T> build() {
            if (validator == null && schema != null) {
                SchemaValidatorSpi<?> v = validatorByFormat.get(schema.format());
                if (v == null) {
                    throw new IllegalStateException("No validator registered for format: " +
                            (schema == null ? "null" : schema.format()));
                }
                // Safe cast because the caller registers a validator that matches the handle's T
                this.validator = (SchemaValidatorSpi<T>) v;
            }
            return new SchemaGuard<>(this);
        }
    }
}
