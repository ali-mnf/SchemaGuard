package com.mnf.validators;

import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import org.apache.avro.Schema;
import org.apache.avro.SchemaCompatibility;
import org.apache.avro.generic.GenericDatumReader;
import org.apache.avro.io.DecoderFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class AvroValidatorSpi implements SchemaValidatorSpi<InputStream> {

    private final CompatibilityPolicy policy;

    public AvroValidatorSpi() { this(CompatibilityPolicy.BACKWARD); }
    public AvroValidatorSpi(CompatibilityPolicy policy) { this.policy = policy; }

    @Override
    public SchemaFormatEnum format() { return SchemaFormatEnum.AVRO; }

    @Override
    public ValidationResult validate(byte[] payload, SchemaHandle<InputStream> schemaHandle) {
        if (payload == null || payload.length == 0) {
            return ValidationResult.fail(List.of("Avro validation failed: empty payload"));
        }

        try {
            Schema avroSchema = loadSchemaCached(schemaHandle);

            // Try binary first
            try {
                var reader  = new GenericDatumReader<>(avroSchema);
                var decoder = DecoderFactory.get().binaryDecoder(payload, null);
                reader.read(null, decoder);
                return ValidationResult.ok();
            } catch (Exception binErr) {
                // Fallback to JSON (dev-friendly)
                try {
                    var reader  = new GenericDatumReader<>(avroSchema);
                    var json    = new String(payload, StandardCharsets.UTF_8);
                    var decoder = DecoderFactory.get().jsonDecoder(avroSchema, json);
                    reader.read(null, decoder);
                    return ValidationResult.ok();
                } catch (Exception jsonErr) {
                    List<String> errs = new ArrayList<>(2);
                    errs.add("Avro validation failed (binary): " + trim(binErr.getMessage()));
                    errs.add("Avro validation failed (json): " + trim(jsonErr.getMessage()));
                    return ValidationResult.fail(errs);
                }
            }
        } catch (Exception e) {
            return ValidationResult.fail(List.of("Avro schema load error: " + trim(e.getMessage())));
        }
    }

    @Override
    public ValidationResult checkCompatibility(SchemaHandle<InputStream> previous,
                                               SchemaHandle<InputStream> next) {
        try (var inPrev = previous.open(); var inNext = next.open()) {
            var oldS = new org.apache.avro.Schema.Parser().parse(inPrev);
            var newS = new org.apache.avro.Schema.Parser().parse(inNext);

            boolean ok;
            switch (policy) {
                case BACKWARD -> ok = isCompat(newS, oldS); // reader=new, writer=old
                case FORWARD  -> ok = isCompat(oldS, newS); // reader=old, writer=new
                case FULL     -> ok = isCompat(newS, oldS) && isCompat(oldS, newS);
                default       -> ok = isCompat(newS, oldS);
            }
            return ok ? ValidationResult.ok()
                    : ValidationResult.fail(java.util.List.of("Avro schemas are incompatible (" + policy + ")"));
        } catch (Exception e) {
            return ValidationResult.fail(java.util.List.of("Avro compatibility check error: " + e.getMessage()));
        }
    }

    // ---- helpers

    private static ValidationResult checkOne(Schema reader, Schema writer) {
        var res = SchemaCompatibility.checkReaderWriterCompatibility(reader, writer);
        if (res.getType() == SchemaCompatibility.SchemaCompatibilityType.COMPATIBLE) {
            return ValidationResult.ok();
        }
        var msgs = res.getResult().getIncompatibilities().stream()
                .map(Object::toString).toList();
        return ValidationResult.fail(msgs);
    }

    private static Schema loadSchemaCached(SchemaHandle<InputStream> handle) {
        // Key can include handle id + a checksum if you have it; here we use id+format for simplicity.
        String key = "avro:" + handle.id();
        return SchemaCache.get(key, () -> {
            try (InputStream in = handle.source().open()) {
                return new Schema.Parser().parse(in);
            } catch (Exception e) {
                throw new RuntimeException("Failed to parse Avro schema for " + handle.id(), e);
            }
        });
    }

    private static String trim(String s) {
        if (s == null) return "unknown";
        s = s.strip();
        return s.length() > 500 ? s.substring(0, 500) + "..." : s;
    }

    private static boolean isCompat(org.apache.avro.Schema reader, org.apache.avro.Schema writer) {
        var res = org.apache.avro.SchemaCompatibility.checkReaderWriterCompatibility(reader, writer);
        return res.getType() == org.apache.avro.SchemaCompatibility.SchemaCompatibilityType.COMPATIBLE;
    }
}
