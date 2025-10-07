package com.mnf.web;

import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaGuard;
import com.mnf.SchemaHandle;
import com.mnf.facade.SchemaGuardFacade;
import com.mnf.registry.FileBasedSchemaRegistry;
import com.mnf.registry.SchemaRegistry;
import com.mnf.validators.JsonSchemaValidatorSpi;
import com.mnf.web.dto.RegisterSchemaRequest;
import com.mnf.web.dto.ValidationRequest;
import com.mnf.web.dto.ValidationResponse;
import org.springframework.web.bind.annotation.*;

import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;



/**
 * Example Spring Boot REST controller demonstrating how to use SchemaGuard
 * for schema registration and validation.
 *
 * Not part of the core library.
 */


@RestController
@RequestMapping("/api/schema")
public class RegistryController {

    private final SchemaRegistry registry;
    private final SchemaGuardFacade facade;

    public RegistryController() {
        // Use file-based registry with default layout: data/ + schema/
        this.registry = new FileBasedSchemaRegistry(
                /*checker*/ null,
                Paths.get("data"),
                Paths.get("schema")
        );
        this.facade = new SchemaGuardFacade(registry);
    }

    @PostMapping("/register")
    public String register(@RequestBody RegisterSchemaRequest req) {
        int v = facade.register(req.topic(), req.format(), Path.of(req.schemaPath()));
        return "ok: " + req.topic() + " -> v" + v;
    }

    @PostMapping("/validate/json")
    public ValidationResponse validateJson(@RequestBody ValidationRequest req) {
        // find latest version for this topic + JSON schema
        int version = registry.getSchemaVersion(req.topic(), SchemaFormatEnum.JSON_SCHEMA);
        if (version <= 0) {
            return ValidationResponse.fail(
                    java.util.List.of("No JSON schema registered for topic '" + req.topic() + "'"));
        }

        // resolve the exact schema snapshot file from the registry
        Path snapshot = registry.snapshotPath(req.topic(), SchemaFormatEnum.JSON_SCHEMA, version);

        // build a handle + guard (generic types matter)
        SchemaHandle<InputStream> handle = new SchemaHandle<>(
                req.topic() + "-v" + version,
                SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(snapshot, SchemaFormatEnum.JSON_SCHEMA)
        );

        SchemaGuard<InputStream> guard = facade.buildGuard(
                req.topic(),
                handle,
                new JsonSchemaValidatorSpi()
        );

        var result = facade.validate(guard, req.payload());
        return result.isValid()
                ? ValidationResponse.ok()
                : ValidationResponse.fail(result.getErrors());
    }
}
