package com.mnf.validators;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * JSON Schema validator using networknt.
 * - Caches compiled schemas (per handle id).
 * - Auto-detects draft from $schema (fallback to V7), or allow forcing via ctor.
 * - Backward-compat check (simple heuristic).
 */
public class JsonSchemaValidatorSpi implements SchemaValidatorSpi<InputStream> {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public enum DraftPolicy {AUTO, V7, V6, V4, D202012, D201909}

    private final DraftPolicy draftPolicy;

    public JsonSchemaValidatorSpi() {
        this(DraftPolicy.AUTO);
    }

    public JsonSchemaValidatorSpi(DraftPolicy draftPolicy) {
        this.draftPolicy = draftPolicy == null ? DraftPolicy.AUTO : draftPolicy;
    }

    @Override
    public SchemaFormatEnum format() {
        return SchemaFormatEnum.JSON_SCHEMA;
    }

    @Override
    public ValidationResult validate(byte[] payload, SchemaHandle<InputStream> schemaHandle) {
        // Quick guards
        if (payload == null || payload.length == 0) {
            return ValidationResult.fail(List.of("Invalid JSON: empty payload"));
        }
        String text = new String(payload, StandardCharsets.UTF_8).trim();
        if (text.isEmpty() || !(text.startsWith("{") || text.startsWith("["))) {
            return ValidationResult.fail(List.of("Invalid JSON: payload must start with '{' or '['"));
        }

        try {
            JsonSchema schema = loadCompiledSchema(schemaHandle);
            JsonNode node = MAPPER.readTree(text);
            Set<ValidationMessage> errors = schema.validate(node);
            if (errors.isEmpty()) return ValidationResult.ok();

            List<String> msgs = errors.stream().map(ValidationMessage::getMessage).collect(Collectors.toList());
            return ValidationResult.fail(msgs);

        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return ValidationResult.fail(List.of("Invalid JSON: " + e.getOriginalMessage()));
        } catch (Exception e) {
            return ValidationResult.fail(List.of("JSON schema validation error: " + safe(e)));
        }
    }

    @Override
    public ValidationResult checkCompatibility(SchemaHandle<InputStream> previous,
                                               SchemaHandle<InputStream> next) {
        // Backward compatibility: the NEXT schema must accept OLD data.
        // Simple rules:
        //  - New required props added? ❌ breaking
        //  - Type narrowed for existing props? ❌ breaking
        //  - Otherwise ✅
        try {
            JsonNode prevRoot, nextRoot;
            try (InputStream inPrev = previous.source().open();
                 InputStream inNext = next.source().open()) {
                prevRoot = MAPPER.readTree(inPrev);
                nextRoot = MAPPER.readTree(inNext);
            }

            List<String> problems = new ArrayList<>();

            // required set comparison
            Set<String> prevReq = readRequired(prevRoot);
            Set<String> nextReq = readRequired(nextRoot);
            // adding new required properties breaks backward compatibility (old instances don't have them)
            Set<String> newlyRequired = new HashSet<>(nextReq);
            newlyRequired.removeAll(prevReq);
            if (!newlyRequired.isEmpty()) {
                problems.add("New required properties introduced: " + newlyRequired);
            }

            // basic type narrowing check for top-level "properties"
            JsonNode prevProps = prevRoot.path("properties");
            JsonNode nextProps = nextRoot.path("properties");
            if (prevProps.isObject() && nextProps.isObject()) {
                Iterator<String> fieldNames = prevProps.fieldNames();
                while (fieldNames.hasNext()) {
                    String name = fieldNames.next();
                    JsonNode prevProp = prevProps.path(name);
                    JsonNode nextProp = nextProps.path(name);
                    if (!nextProp.isMissingNode()) {
                        Set<String> prevTypes = normalizeTypes(prevProp.get("type"));
                        Set<String> nextTypes = normalizeTypes(nextProp.get("type"));
                        // If nextTypes is a strict subset of prevTypes -> narrowing (potentially breaking)
                        if (!prevTypes.isEmpty() && !nextTypes.isEmpty()
                                && !prevTypes.equals(nextTypes)
                                && prevTypes.containsAll(nextTypes) && !nextTypes.containsAll(prevTypes)) {
                            problems.add("Type narrowed for property '" + name + "': " + prevTypes + " -> " + nextTypes);
                        }
                    }
                }
            }

            if (problems.isEmpty()) return ValidationResult.ok();
            return ValidationResult.fail(problems);

        } catch (Exception e) {
            return ValidationResult.fail(List.of("JSON schema compatibility error: " + safe(e)));
        }
    }

    // ---------- helpers

    private JsonSchema loadCompiledSchema(SchemaHandle<InputStream> handle) {
        String key = "json:" + handle.id(); // if you have checksum, prefer "json:<id>:<checksum>"
        return SchemaCache.get(key, () -> {
            try (InputStream in = handle.source().open()) {
                JsonNode schemaNode = MAPPER.readTree(in);
                JsonSchemaFactory factory = factoryFor(schemaNode);
                return factory.getSchema(schemaNode);
            } catch (Exception e) {
                throw new RuntimeException("Failed to compile JSON schema for " + handle.id(), e);
            }
        });
    }

    private JsonSchemaFactory factoryFor(JsonNode schemaNode) {
        if (draftPolicy != DraftPolicy.AUTO) {
            return JsonSchemaFactory.getInstance(toFlag(draftPolicy));
        }
        // AUTO: detect via "$schema"
        String uri = Optional.ofNullable(schemaNode.get("$schema")).map(JsonNode::asText).orElse("");
        if (uri.contains("2020-12")) return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
        if (uri.contains("2019-09")) return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V201909);
        if (uri.contains("draft-07")) return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
        if (uri.contains("draft-06")) return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V6);
        if (uri.contains("draft-04")) return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V4);
        // fallback
        return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
    }

    private SpecVersion.VersionFlag toFlag(DraftPolicy p) {
        return switch (p) {
            case D202012 -> SpecVersion.VersionFlag.V202012;
            case D201909 -> SpecVersion.VersionFlag.V201909;
            case V7 -> SpecVersion.VersionFlag.V7;
            case V6 -> SpecVersion.VersionFlag.V6;
            case V4 -> SpecVersion.VersionFlag.V4;
            case AUTO -> SpecVersion.VersionFlag.V7; // never used
        };
    }

    private static Set<String> readRequired(JsonNode root) {
        JsonNode req = root.path("required");
        if (!req.isArray()) return Collections.emptySet();
        Set<String> s = new HashSet<>();
        req.forEach(n -> s.add(n.asText()));
        return s;
    }

    private static Set<String> normalizeTypes(JsonNode typeNode) {
        if (typeNode == null || typeNode.isMissingNode()) return Collections.emptySet();
        if (typeNode.isTextual()) return Set.of(typeNode.asText());
        if (typeNode.isArray()) {
            Set<String> s = new HashSet<>();
            typeNode.forEach(n -> {
                if (n.isTextual()) s.add(n.asText());
            });
            return s;
        }
        return Collections.emptySet();
    }

    private static String safe(Throwable t) {
        String m = t.getMessage();
        if (m == null) return t.getClass().getSimpleName();
        m = m.strip();
        return m.length() > 500 ? m.substring(0, 500) + "..." : m;
    }
}
