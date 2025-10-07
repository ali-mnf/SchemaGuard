package com.mnf.facade;

import com.mnf.*;
import com.mnf.registry.SchemaRegistry;
import com.mnf.validators.SchemaValidatorSpi;
import com.mnf.validators.ValidationResult;

import java.nio.file.Path;
import java.util.Objects;


public class SchemaGuardFacade {

    private final SchemaRegistry registry;

    public SchemaGuardFacade(SchemaRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }


    public int register(String topic, SchemaFormatEnum format, Path schemaFile) {
        return registry.registerSchema(topic, format, schemaFile);
    }


    public <T> SchemaGuard<T> buildGuard(String topic, SchemaHandle<T> handle, SchemaValidatorSpi<T> validator) {
        return SchemaGuard.<T>builder()
                .topic(topic)
                .schemaHandle(handle)
                .validator(validator)
                .build();
    }


    public <T> ValidationResult validate(SchemaGuard<T> guard, byte[] payload) {
        return guard.validateBytes(payload);
    }


    public <T> ValidationResult validate(SchemaGuard<T> guard, String text) {
        return guard.validate(text);
    }


    public int currentVersion(String topic, SchemaFormatEnum format) {
        return registry.getSchemaVersion(topic, format);
    }


    public String currentVersionTag(String topic, SchemaFormatEnum format) {
        return registry.currentVersionTag(topic, format);
    }

    public SchemaRegistry registry() {
        return registry;
    }
}
