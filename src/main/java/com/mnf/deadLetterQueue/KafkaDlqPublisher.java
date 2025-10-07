package com.mnf.deadLetterQueue;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;

import java.util.Properties;

public class KafkaDlqPublisher implements DlqPublisher {

    private final KafkaProducer<String, byte[]> producer;
    private final String topic;
    private final DlqOptions options;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public KafkaDlqPublisher(String bootstrap, String dlqTopic, DlqOptions options, Properties extra) {
        this.topic = dlqTopic;
        this.options = (options == null ? DlqOptions.defaults() : options);

        Properties p = new Properties();
        p.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        p.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, org.apache.kafka.common.serialization.StringSerializer.class.getName());
        p.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, org.apache.kafka.common.serialization.ByteArraySerializer.class.getName());
        if (extra != null) p.putAll(extra);
        this.producer = new KafkaProducer<>(p);
    }

    @Override
    public void publish(DlqRecord r) throws Exception {
        byte[] body = MAPPER.writeValueAsBytes(r);
        if (body.length > options.maxPayloadBytes()) {
            DlqRecord shrunk = new DlqRecord(
                    r.originalTopic(), r.originalPartition(), r.originalOffset(), r.originalTimestamp(),
                    r.schemaVersion(), r.validationErrors(), r.key(), new byte[0], r.headers());
            body = MAPPER.writeValueAsBytes(shrunk);
        }
        String keyForPartition = switch (options.partitionBy()) {
            case KEY_HASH -> r.key();
            case SOURCE_PARTITION -> r.originalTopic() + "-" + r.originalPartition();
            default -> null;
        };
        ProducerRecord<String, byte[]> rec = new ProducerRecord<>(topic, keyForPartition, body);
        producer.send(rec);
    }

    @Override
    public void close() {
        producer.flush();
        producer.close();
    }

}
