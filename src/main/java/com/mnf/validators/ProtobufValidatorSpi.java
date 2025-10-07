package com.mnf.validators;

import com.google.protobuf.Descriptors;
import com.google.protobuf.DynamicMessage;
import com.google.protobuf.util.JsonFormat;
import com.mnf.ProtoSupport;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

public class ProtobufValidatorSpi implements SchemaValidatorSpi<InputStream> {

    @Override
    public SchemaFormatEnum format() {
        return SchemaFormatEnum.PROTOBUF;
    }

    @Override
    public ValidationResult validate(byte[] payload, SchemaHandle<InputStream> schemaHandle) {
        if (payload == null || payload.length == 0) {
            return ValidationResult.fail(List.of("Protobuf validation failed: empty payload"));
        }

        final String fullName = schemaHandle.id();
        try {
            Descriptors.Descriptor descriptor = loadDescriptorCached(schemaHandle, fullName);
            DynamicMessage.Builder builder = DynamicMessage.newBuilder(descriptor);


            try {
                builder.clear().mergeFrom(payload);
                return ValidationResult.ok();
            } catch (Exception binErr) {

                try {
                    String json = new String(payload, StandardCharsets.UTF_8);
                    JsonFormat.parser().ignoringUnknownFields().merge(json, builder);
                    return ValidationResult.ok();
                } catch (Exception jsonErr) {
                    return ValidationResult.fail(List.of(
                            "Protobuf validation failed (binary): " + trim(binErr.getMessage()),
                            "Protobuf validation failed (json): " + trim(jsonErr.getMessage())
                    ));
                }
            }
        } catch (Exception e) {
            return ValidationResult.fail(List.of("Protobuf descriptor load error: " + trim(e.getMessage())));
        }
    }

    @Override
    public ValidationResult checkCompatibility(SchemaHandle<InputStream> previous,
                                               SchemaHandle<InputStream> next) {

        try {
            Descriptors.Descriptor prev = loadDescriptorCached(previous, previous.id());
            Descriptors.Descriptor nxt = loadDescriptorCached(next, next.id());

            List<String> problems = new ArrayList<>();

            Map<Integer, Descriptors.FieldDescriptor> prevByNum = indexByNumber(prev.getFields());
            Map<Integer, Descriptors.FieldDescriptor> nextByNum = indexByNumber(nxt.getFields());

            for (var entry : prevByNum.entrySet()) {
                int num = entry.getKey();
                var oldF = entry.getValue();
                var newF = nextByNum.get(num);
                if (newF == null) {
                    problems.add("Field number removed: " + num + " (" + oldF.getFullName() + ")");
                    continue;
                }
                if (oldF.isRepeated() != newF.isRepeated()) {
                    problems.add("Field label changed at #" + num + ": repeated=" + oldF.isRepeated() + " -> " + newF.isRepeated());
                }

                if (oldF.getJavaType() != newF.getJavaType()) {
                    problems.add("Field type changed at #" + num + ": " + oldF.getJavaType() + " -> " + newF.getJavaType());
                }

                if (oldF.getJavaType() == Descriptors.FieldDescriptor.JavaType.ENUM) {
                    var oldEnum = oldF.getEnumType();
                    var newEnum = newF.getEnumType();
                    Set<Integer> oldNums = oldEnum.getValues().stream().map(Descriptors.EnumValueDescriptor::getNumber).collect(Collectors.toSet());
                    Set<Integer> newNums = newEnum.getValues().stream().map(Descriptors.EnumValueDescriptor::getNumber).collect(Collectors.toSet());
                    if (!newNums.containsAll(oldNums)) {
                        Set<Integer> missing = new HashSet<>(oldNums);
                        missing.removeAll(newNums);
                        problems.add("Enum values removed for field #" + num + " (" + oldF.getFullName() + "): " + missing);
                    }
                }

            }

            if (problems.isEmpty()) return ValidationResult.ok();
            return ValidationResult.fail(problems);

        } catch (Exception e) {
            return ValidationResult.fail(List.of("Protobuf compatibility check error: " + trim(e.getMessage())));
        }
    }



    private static Map<Integer, Descriptors.FieldDescriptor> indexByNumber(List<Descriptors.FieldDescriptor> fields) {
        Map<Integer, Descriptors.FieldDescriptor> map = new HashMap<>(fields.size() * 2);
        for (var f : fields) map.put(f.getNumber(), f);
        return map;
    }

    private static Descriptors.Descriptor loadDescriptorCached(SchemaHandle<InputStream> handle, String fullName) {

        String key = "proto:" + handle.id();
        return SchemaCache.get(key, () -> {
            try (InputStream in = handle.source().open()) {
                return ProtoSupport.findDescriptor(in, fullName);
            } catch (Exception e) {
                throw new RuntimeException("Failed to load descriptor for " + fullName, e);
            }
        });
    }

    private static String trim(String s) {
        if (s == null) return "unknown";
        s = s.strip();
        return s.length() > 500 ? s.substring(0, 500) + "..." : s;
    }
}
