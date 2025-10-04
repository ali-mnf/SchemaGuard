package com.mnf;

import com.google.protobuf.DescriptorProtos;
import com.google.protobuf.Descriptors;

import java.io.InputStream;
import java.util.*;

/**
 * Utilities for loading message descriptors from a FileDescriptorSet (.desc).
 */
public final class ProtoSupport {

    private ProtoSupport() {}

    /**
     * Find a message descriptor by fully-qualified name (e.g. "user.UserCreated" or ".user.UserCreated")
     * inside a descriptor set stream produced by protoc --descriptor_set_out.
     *
     * @throws IllegalArgumentException if the message cannot be found or the set cannot be built
     */
    public static Descriptors.Descriptor findDescriptor(InputStream descSetStream, String fullName) throws Exception {
        Objects.requireNonNull(descSetStream, "descSetStream");
        Objects.requireNonNull(fullName, "fullName");

        // Normalize: strip leading dot if present
        final String target = fullName.startsWith(".") ? fullName.substring(1) : fullName;

        // Parse the descriptor set
        DescriptorProtos.FileDescriptorSet fds = DescriptorProtos.FileDescriptorSet.parseFrom(descSetStream);

        // Index protos by file name for recursive build
        Map<String, DescriptorProtos.FileDescriptorProto> protoByName = new HashMap<>(fds.getFileCount() * 2);
        for (DescriptorProtos.FileDescriptorProto p : fds.getFileList()) {
            protoByName.put(p.getName(), p);
        }

        // Memoized build of FileDescriptor with proper dependency resolution
        Map<String, Descriptors.FileDescriptor> built = new HashMap<>();
        for (String name : protoByName.keySet()) {
            buildFileDescriptor(name, protoByName, built);
        }

        // Walk all message descriptors (including nested) and index by fully-qualified name
        Map<String, Descriptors.Descriptor> messagesByFqn = new HashMap<>();
        for (Descriptors.FileDescriptor fd : built.values()) {
            String pkg = fd.getPackage(); // may be empty
            for (Descriptors.Descriptor top : fd.getMessageTypes()) {
                indexMessage(pkg, top, messagesByFqn);
            }
        }

        Descriptors.Descriptor desc = messagesByFqn.get(target);
        if (desc != null) return desc;

        // Helpful error with suggestions
        String hint = suggestionsFor(target, messagesByFqn.keySet());
        throw new IllegalArgumentException("Message type not found: " + target + hint);
    }

    // ---- internal helpers ----

    private static Descriptors.FileDescriptor buildFileDescriptor(
            String name,
            Map<String, DescriptorProtos.FileDescriptorProto> protoByName,
            Map<String, Descriptors.FileDescriptor> built
    ) throws Descriptors.DescriptorValidationException {
        Descriptors.FileDescriptor already = built.get(name);
        if (already != null) return already;

        DescriptorProtos.FileDescriptorProto proto = protoByName.get(name);
        if (proto == null) {
            // Safer: just throw IllegalStateException if dep is missing
            throw new IllegalStateException("Missing dependency proto: " + name);
        }

        // Build dependencies recursively
        List<Descriptors.FileDescriptor> deps = new ArrayList<>(proto.getDependencyCount());
        for (String depName : proto.getDependencyList()) {
            deps.add(buildFileDescriptor(depName, protoByName, built));
        }

        Descriptors.FileDescriptor fd =
                Descriptors.FileDescriptor.buildFrom(proto, deps.toArray(Descriptors.FileDescriptor[]::new));
        built.put(name, fd);
        return fd;
    }


    /** Recursively index a message and its nested types using fully-qualified names like "pkg.Outer.Inner". */
    private static void indexMessage(String pkg, Descriptors.Descriptor msg, Map<String, Descriptors.Descriptor> out) {
        String fqn = (pkg == null || pkg.isBlank()) ? msg.getFullName() : msg.getFullName(); // getFullName already includes package + nesting
        out.put(fqn, msg);
        for (Descriptors.Descriptor nested : msg.getNestedTypes()) {
            indexMessage(pkg, nested, out);
        }
    }

    private static String suggestionsFor(String target, Collection<String> candidates) {
        if (candidates.isEmpty()) return "";
        // Give up to 5 close names by simple heuristic (suffix or Levenshtein-like distance)
        List<String> hits = new ArrayList<>();
        for (String c : candidates) {
            if (c.endsWith(target) || target.endsWith(c) || commonPrefixLen(c, target) >= 3) {
                hits.add(c);
            }
            if (hits.size() == 5) break;
        }
        if (hits.isEmpty()) return "\nAvailable messages: " + preview(candidates, 5);
        return "\nDid you mean: " + String.join(", ", hits);
    }

    private static int commonPrefixLen(String a, String b) {
        int n = Math.min(a.length(), b.length());
        int i = 0;
        while (i < n && a.charAt(i) == b.charAt(i)) i++;
        return i;
    }

    private static String preview(Collection<String> values, int max) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        for (String v : values) {
            if (i++ > 0) sb.append(", ");
            sb.append(v);
            if (i >= max) break;
        }
        if (values.size() > max) sb.append(", …");
        return sb.toString();
    }
}
