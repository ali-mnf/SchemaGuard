package com.mnf.facade;

import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaGuard;
import com.mnf.SchemaHandle;
import com.mnf.registry.SchemaRegistry;
import com.mnf.validators.SchemaValidatorSpi;
import com.mnf.validators.ValidationResult;

import java.nio.file.Path;
import java.util.Objects;

public final class SchemaGuardFacade {

    private final SchemaRegistry registry;

    public SchemaGuardFacade(SchemaRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** Register a schema file for a topic/format. Returns new/current version. */
    public int register(String topic, SchemaFormatEnum format, Path schemaFile) {
        return registry.registerSchema(topic, format, schemaFile);
    }

    /** Build a guard backed by a handle + validator (fully generic). */
    public <T> SchemaGuard<T> buildGuard(String topic, SchemaHandle<T> handle, SchemaValidatorSpi<T> validator) {
        return SchemaGuard.<T>builder()
                .topic(topic)
                .schemaHandle(handle)
                .validator(validator)
                .build();
    }

    /** Validate bytes using the given guard. */
    public <T> ValidationResult validate(SchemaGuard<T> guard, byte[] payload) {
        return guard.validateBytes(payload);
    }

    /** Validate text (JSON) using the given guard. */
    public <T> ValidationResult validate(SchemaGuard<T> guard, String text) {
        return guard.validate(text);
    }

    public int currentVersion(String topic, SchemaFormatEnum format) {
        return registry.getSchemaVersion(topic, format);
    }

    public String currentVersionTag(String topic, SchemaFormatEnum format) {
        return registry.currentVersionTag(topic, format);
    }
}
