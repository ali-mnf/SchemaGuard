package com.mnf.deadLetterQueue;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;

import java.util.Properties;

public class DlqPublisher implements AutoCloseable {

    private final KafkaProducer<String, String> producer;
    private final String dlqTopic;
    private static final ObjectMapper mapper = new ObjectMapper();

    public DlqPublisher(String bootstrapServers, String dlqTopic) {
        this.dlqTopic = dlqTopic;
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, org.apache.kafka.common.serialization.StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, org.apache.kafka.common.serialization.StringSerializer.class.getName());
        this.producer = new KafkaProducer<>(props);
    }

    public void publish(DlqRecord record) {
        try {
            String json = mapper.writeValueAsString(record);
            producer.send(new ProducerRecord<>(dlqTopic, record.key, json));
            System.out.println("📤 Sent to DLQ: " + dlqTopic);
        } catch (Exception e) {
            throw new RuntimeException("Failed to publish DLQ record", e);
        }
    }

    @Override
    public void close() {
        producer.flush();
        producer.close();
    }
}
