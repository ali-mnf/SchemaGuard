import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaGuard;
import com.mnf.SchemaHandle;
import com.mnf.validators.JsonSchemaValidatorSpi;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

@Disabled("Enable to run with Testcontainers Kafka")
public class KafkaIntegrationExampleTest {

    static KafkaContainer kafka = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    @BeforeAll static void startKafka() { kafka.start(); }
    @AfterAll  static void stopKafka()  { kafka.stop();  }

    @Test
    void jsonRoundTrip() throws Exception {
        String bootstrap = kafka.getBootstrapServers();
        String topic = "users-json-topic";

        Path schemaPath = Path.of("src/test/resources/schema/json/user-v1.json");
        SchemaHandle<InputStream> handle = new SchemaHandle<>(
                "users-v1",
                SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(schemaPath, SchemaFormatEnum.JSON_SCHEMA)
        );

        SchemaGuard<InputStream> guard = SchemaGuard.<InputStream>builder()
                .topic(topic)
                .schemaHandle(handle)
                .registerValidator(new JsonSchemaValidatorSpi())
                .build();

        Properties pp = new Properties();
        pp.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        pp.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        pp.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());

        Properties cp = new Properties();
        cp.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        cp.put(ConsumerConfig.GROUP_ID_CONFIG, "sg-it");
        cp.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        cp.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        cp.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(pp);
             KafkaConsumer<String, String> consumer = new KafkaConsumer<>(cp)) {

            consumer.subscribe(List.of(topic));

            String valid = "{ \"id\":\"u1\", \"name\":\"Alice\", \"age\":25 }";

            assertTrue(guard.validate(valid).isValid(), "Payload should be valid against JSON schema");

            producer.send(new ProducerRecord<>(topic, "k1", valid)).get();

            var records = consumer.poll(Duration.ofSeconds(5));
            assertTrue(records.count() > 0, "Should read at least one record");
            var rec = records.iterator().next();
            assertNotNull(rec);
            assertEquals("k1", rec.key());
            assertTrue(rec.value().contains("Alice"), "Value should contain 'Alice'");
        }
    }
}
