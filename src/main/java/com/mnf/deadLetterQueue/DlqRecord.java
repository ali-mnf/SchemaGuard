package com.mnf.deadLetterQueue;

import java.time.Instant;
import java.util.List;

public record DlqRecord(
        String originalTopic,
        int originalPartition,
        long originalOffset,
        long originalTimestamp,
        String schemaVersion,
        List<String> validationErrors,
        String key,
        byte[] value,
        java.util.Map<String, byte[]> headers
) {
}
