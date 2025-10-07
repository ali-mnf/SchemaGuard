package com.mnf.deadLetterQueue;

public record DlqOptions(int maxPayloadBytes,
                         boolean includeHeaders,
                         PartitionStrategy partitionBy
) {
    public enum PartitionStrategy {NONE, KEY_HASH, SOURCE_PARTITION}

    public static DlqOptions defaults() {
        return new DlqOptions(128_000, true, PartitionStrategy.SOURCE_PARTITION);
    }
}
