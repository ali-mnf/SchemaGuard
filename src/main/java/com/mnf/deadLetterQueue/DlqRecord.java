package com.mnf.deadLetterQueue;

import java.time.Instant;
import java.util.List;

public class DlqRecord {

    public String originalTopic;
    public Integer originalPartition;
    public Long originalOffset;
    public Long originalTimestamp;

    public String schemaVersion;
    public List<String> validationErrors;

    public String key;
    public String value;

    public static DlqRecord of(String topic, Integer partition, Long offset, Long timestamp,
                               String schemaVersion, List<String> errors,
                               String key, String value) {
        DlqRecord r = new DlqRecord();
        r.originalTopic = topic;
        r.originalPartition = partition;
        r.originalOffset = offset;
        r.originalTimestamp = (timestamp != null ? timestamp : Instant.now().toEpochMilli());
        r.schemaVersion = schemaVersion;
        r.validationErrors = errors;
        r.key = key;
        r.value = value;
        return r;
    }
}
