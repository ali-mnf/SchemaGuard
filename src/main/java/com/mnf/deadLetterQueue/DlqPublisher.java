package com.mnf.deadLetterQueue;

public interface DlqPublisher extends AutoCloseable {

    void publish(DlqRecord record) throws Exception;

    @Override
    default void close() {
    }
}
