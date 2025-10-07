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
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class JsonSchemaValidatorSpi implements SchemaValidatorSpi<InputStream> {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public SchemaFormatEnum format() {
        return SchemaFormatEnum.JSON_SCHEMA;
    }

    @Override
    public ValidationResult validate(byte[] payload, SchemaHandle<InputStream> schemaHandle) {
        try (InputStream in = schemaHandle.source().open()) {
            JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
            JsonSchema schema = factory.getSchema(in);

            String text = new String(payload, StandardCharsets.UTF_8);
            String trimmed = (text == null) ? "" : text.trim();
            if (trimmed.isEmpty() || !(trimmed.startsWith("{") || trimmed.startsWith("["))) {
                return ValidationResult.fail(List.of("Invalid JSON: payload must start with '{' or '['"));
            }

            JsonNode node = MAPPER.readTree(trimmed);
            Set<ValidationMessage> errors = schema.validate(node);
            if (errors.isEmpty()) return ValidationResult.ok();

            List<String> msgs = errors.stream()
                    .map(ValidationMessage::getMessage)
                    .collect(Collectors.toList());
            return ValidationResult.fail(msgs);

        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return ValidationResult.fail(List.of("Invalid JSON: " + e.getOriginalMessage()));
        } catch (Exception e) {
            return ValidationResult.fail(List.of("JSON schema load/validate error: " + e.getMessage()));
        }
    }

    /**
     * Minimal deterministic compatibility check for tests:
     * - If the two schema documents are byte-for-byte equivalent as JSON trees -> compatible
     * - Else -> incompatible
     * <p>
     * You can later replace this with a semantic checker (properties/required/type/ranges/enums).
     */
    @Override
    public ValidationResult checkCompatibility(SchemaHandle<InputStream> previous,
                                               SchemaHandle<InputStream> next) {
        try (InputStream inPrev = previous.source().open();
             InputStream inNext = next.source().open()) {

            JsonNode prevNode = MAPPER.readTree(inPrev);
            JsonNode nextNode = MAPPER.readTree(inNext);

            var prevReq = requiredAtRoot(prevNode);
            var nextReq = requiredAtRoot(nextNode);

            var newlyRequired = new java.util.LinkedHashSet<String>(nextReq);
            newlyRequired.removeAll(prevReq);

            if (!newlyRequired.isEmpty()) {
                return ValidationResult.fail(
                        java.util.List.of("New required properties: " + String.join(", ", newlyRequired))
                );
            }

            if (prevNode.equals(nextNode)) {
                return ValidationResult.ok();
            }

            return ValidationResult.fail(
                    java.util.List.of("JSON compatibility check failed: schema documents differ")
            );

        } catch (Exception e) {
            return ValidationResult.fail(
                    java.util.List.of("JSON compatibility check error: " + e.getMessage()));
        }
    }

    /**
     * Extracts the set of required properties at the schema root if it's an object schema.
     */
    private static java.util.Set<String> requiredAtRoot(JsonNode schema) {
        if (!isObjectSchema(schema)) return java.util.Set.of();
        var req = schema.get("required");
        if (req == null || !req.isArray()) return java.util.Set.of();

        var out = new java.util.LinkedHashSet<String>();
        for (var it = req.elements(); it.hasNext(); ) {
            var n = it.next();
            if (n.isTextual()) out.add(n.asText());
        }
        return out;
    }

    private static boolean isObjectSchema(JsonNode schema) {
        var t = schema.get("type");
        return t != null && t.isTextual() && "object".equals(t.asText());
    }

}
