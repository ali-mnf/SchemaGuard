package com.mnf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.util.Iterator;

public class SchemaCompatibilityChecker {

    private static final ObjectMapper mapper = new ObjectMapper();

    public static boolean isCompatible(String oldSchemaPath, String newSchemaPath) {
        try {
            JsonNode oldSchema = mapper.readTree(new File(oldSchemaPath));
            JsonNode newSchema = mapper.readTree(new File(newSchemaPath));

            JsonNode oldProps = oldSchema.get("properties");
            JsonNode newProps = newSchema.get("properties");

            // Check for removed fields
            Iterator<String> fieldNames = oldProps.fieldNames();
            while (fieldNames.hasNext()) {
                String field = fieldNames.next();
                if (!newProps.has(field)) {
                    System.out.println("❌ Breaking change: field '" + field + "' removed.");
                    return false;
                }
            }

            // Check required fields type changes
            Iterator<String> newFields = newProps.fieldNames();
            while (newFields.hasNext()) {
                String field = newFields.next();
                if (oldProps.has(field)) {
                    String oldType = oldProps.get(field).get("type").asText();
                    String newType = newProps.get(field).get("type").asText();
                    if (!oldType.equals(newType)) {
                        System.out.println("❌ Breaking change: field '" + field + "' type changed from " + oldType + " to " + newType);
                        return false;
                    }
                }
            }

            System.out.println("✅ Schema is compatible with previous version.");
            return true;
        } catch (Exception e) {
            throw new RuntimeException("Failed to compare schemas", e);
        }
    }
}
