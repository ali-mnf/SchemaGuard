package com.mnf.deadLetterQueue;

import com.mnf.SchemaGuard;
import com.mnf.validators.ValidationResult;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;

import java.io.InputStream;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Properties;
import java.util.function.BiConsumer;

public class KafkaGuardedConsumer {

    public interface ValidHandler {
        void onValid(ConsumerRecord<String, byte[]> r);
    }

    private final KafkaConsumer<String, byte[]> consumer;
    private final Map<String, SchemaGuard<InputStream>> guardsByTopic;
    private final DlqPublisher dlq;
    private final BiConsumer<String, Throwable> errorLogger;

    public KafkaGuardedConsumer(
            Properties consumerProps,
            Collection<String> topics,
            Map<String, SchemaGuard<InputStream>> guardsByTopic,
            DlqPublisher dlq,
            BiConsumer<String, Throwable> errorLogger
    ) {
        this.consumer = new KafkaConsumer<>(consumerProps);
        this.consumer.subscribe(topics);
        this.guardsByTopic = guardsByTopic;
        this.dlq = dlq;
        this.errorLogger = (errorLogger == null) ? (msg, t) -> {
            if (t != null) t.printStackTrace();
        } : errorLogger;
    }

    public void pollLoop(Duration timeout, ValidHandler handler) {
        while (true) {
            ConsumerRecords<String, byte[]> batch = consumer.poll(timeout);
            if (batch.isEmpty()) continue;

            for (ConsumerRecord<String, byte[]> rec : batch) {
                SchemaGuard<InputStream> guard = guardsByTopic.get(rec.topic());
                if (guard == null) {
                    errorLogger.accept("No guard configured for topic " + rec.topic(), null);
                    continue;
                }

                byte[] payload = rec.value();
                ValidationResult res = guard.validateBytes(payload);

                if (res.isValid()) {
                    handler.onValid(rec);
                } else {
                    try {
                        var headers = guard.metadataHeaders();
                        DlqRecord dr = new DlqRecord(
                                rec.topic(), rec.partition(), rec.offset(), rec.timestamp(),
                                guard.currentVersionTag(), res.getErrors(),
                                rec.key(), payload, headers
                        );
                        dlq.publish(dr);
                    } catch (Exception e) {
                        errorLogger.accept("DLQ publish failed for " + rec.topic() + "@" + rec.offset(), e);
                    }
                }
            }
            consumer.commitAsync();
        }
    }

    public void close() {
        try {
            consumer.close();
        } catch (Exception ignored) {
        }
        try {
            dlq.close();
        } catch (Exception ignored) {
        }
    }
}
