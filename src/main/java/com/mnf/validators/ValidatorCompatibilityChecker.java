package com.mnf.validators;

import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public class ValidatorCompatibilityChecker implements CompatibilityChecker {

    private final Map<SchemaFormatEnum, SchemaValidatorSpi<InputStream>> byFormat =
            new ConcurrentHashMap<>(); // thread-safe

    /** Register a validator to be used for compatibility checks of its format. */
    public ValidatorCompatibilityChecker register(SchemaValidatorSpi<InputStream> v) {
        Objects.requireNonNull(v, "validator");
        byFormat.put(v.format(), v);
        return this;
    }

    @Override
    public ValidationResult check(Path previousSchema, Path nextSchema, SchemaFormatEnum format) {
        try {
            Objects.requireNonNull(format, "format");
            Objects.requireNonNull(previousSchema, "previousSchema");
            Objects.requireNonNull(nextSchema, "nextSchema");

            if (!Files.exists(previousSchema)) {
                // no prior version snapshot → treat as compatible
                return ValidationResult.ok();
            }
            if (!Files.exists(nextSchema)) {
                return ValidationResult.fail(java.util.List.of("Next schema file does not exist: " + nextSchema));
            }

            SchemaValidatorSpi<InputStream> v = byFormat.get(format);
            if (v == null) {
                // no registered validator for this format → consider compatible
                return ValidationResult.ok();
            }

            SchemaHandle<InputStream> prevHandle =
                    new SchemaHandle<>("prev", format, new FileSchemaSource(previousSchema, format));
            SchemaHandle<InputStream> nextHandle =
                    new SchemaHandle<>("next", format, new FileSchemaSource(nextSchema, format));

            return v.checkCompatibility(prevHandle, nextHandle);

        } catch (Exception e) {
            // normalize unexpected exceptions into a failed result
            String msg = e.getMessage();
            if (msg == null || msg.isBlank()) msg = e.getClass().getSimpleName();
            return ValidationResult.fail(java.util.List.of("Compatibility checker error: " + msg));
        }
    }

    // Optional ergonomic overloads:

    /** Check using already-built handles (avoids forcing FileSchemaSource). */
    public ValidationResult check(SchemaHandle<InputStream> previous, SchemaHandle<InputStream> next) {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(next, "next");
        if (previous.format() != next.format()) {
            return ValidationResult.fail(java.util.List.of(
                    "Formats differ: " + previous.format() + " vs " + next.format()));
        }
        SchemaValidatorSpi<InputStream> v = byFormat.get(previous.format());
        if (v == null) return ValidationResult.ok();
        try {
            return v.checkCompatibility(previous, next);
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.isBlank()) msg = e.getClass().getSimpleName();
            return ValidationResult.fail(java.util.List.of("Compatibility checker error: " + msg));
        }
    }
}
