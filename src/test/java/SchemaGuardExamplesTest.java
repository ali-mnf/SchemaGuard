import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaGuard;
import com.mnf.SchemaHandle;
import com.mnf.registry.FileBasedSchemaRegistry;
import com.mnf.registry.SchemaRegistry;
import com.mnf.validators.AvroValidatorSpi;
import com.mnf.validators.CompatibilityPolicy;
import com.mnf.validators.JsonSchemaValidatorSpi;
import com.mnf.validators.ProtobufValidatorSpi;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class SchemaGuardExamplesTest {

    // ---------- resource helpers ----------
    private static Path resource(String cpPath) {
        try {
            URL url = Objects.requireNonNull(
                    SchemaGuardExamplesTest.class.getClassLoader().getResource(cpPath),
                    "Missing test resource: " + cpPath
            );
            return Paths.get(url.toURI());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Optional<Path> resourceOptional(String cpPath) {
        try {
            URL url = SchemaGuardExamplesTest.class.getClassLoader().getResource(cpPath);
            return (url == null) ? Optional.empty() : Optional.of(Paths.get(url.toURI()));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    // ---------- classpath-backed schema files (these DO exist) ----------
    private final Path JSON_SCHEMA = resource("schema/json/user-v1.json");
    private final Path AVRO_SCHEMA = resource("schema/avro/user-v1.avsc");
    // NOTE: PROTO desc may not exist — resolve lazily inside the disabled test.

    // ---------- JSON example ----------
    @Test
    void json_validation_valid_and_invalid() throws IOException {
        SchemaHandle<InputStream> handle = new SchemaHandle<>(
                "users-v1",
                SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(JSON_SCHEMA, SchemaFormatEnum.JSON_SCHEMA)
        );

        // Temp registry root so tests don’t write to your repo
        var tmpRoot = Files.createTempDirectory("sg-reg-");
        SchemaRegistry registry = new com.mnf.registry.FileBasedSchemaRegistry(
                /*checker*/ null,
                tmpRoot.resolve("data"),
                tmpRoot.resolve("schema")
        );

        SchemaGuard<InputStream> guard = SchemaGuard.<InputStream>builder()
                .topic("users-json-topic")
                .schemaHandle(handle)
                .registerValidator(new JsonSchemaValidatorSpi())
                .registry(registry)
                .registrySchemaPath(JSON_SCHEMA)
                .build();

        String valid   = "{ \"id\":\"u1\", \"name\":\"Alice\", \"age\":25 }";
        String invalid = "{ \"id\":\"u2\", \"name\":\"Bob\" }"; // missing age

        assertTrue(guard.validate(valid).isValid(), "valid JSON should pass schema");
        assertFalse(guard.validate(invalid).isValid(), "missing required field should fail");
    }

    // ---------- Avro example ----------
    @Test
    void avro_validation_binary_and_json() {
        SchemaHandle<InputStream> handle = new SchemaHandle<>(
                "user-v1",
                SchemaFormatEnum.AVRO,
                new FileSchemaSource(AVRO_SCHEMA, SchemaFormatEnum.AVRO)
        );

        SchemaGuard<InputStream> guard = SchemaGuard.<InputStream>builder()
                .topic("users-avro-topic")
                .schemaHandle(handle)
                .registerValidator(new AvroValidatorSpi(CompatibilityPolicy.BACKWARD))
                .build();

        byte[] ok  = "{\"id\":\"u1\",\"name\":\"Alice\"}".getBytes();
        byte[] bad = "{\"id\":1,\"name\":true}".getBytes();

        assertTrue(guard.validateBytes(ok).isValid(),  "valid Avro JSON should pass");
        assertFalse(guard.validateBytes(bad).isValid(), "type mismatches should fail");
    }

    // ---------- Protobuf example (disabled until descriptor is generated) ----------
    @Test
    @Disabled("Enable after generating descriptor: protoc --include_imports --descriptor_set_out=src/test/resources/schema/proto/user.desc src/test/proto/user.proto")
    void protobuf_validation_binary_and_json() {
        Path protoDesc = resourceOptional("schema/proto/user.desc")
                .orElseThrow(() -> new IllegalStateException("Generate schema/proto/user.desc to enable this test"));

        SchemaHandle<InputStream> handle = new SchemaHandle<>(
                "com.mnf.proto.UserCreated", // fully-qualified message name
                SchemaFormatEnum.PROTOBUF,
                new FileSchemaSource(protoDesc, SchemaFormatEnum.PROTOBUF)
        );

        SchemaGuard<InputStream> guard = SchemaGuard.<InputStream>builder()
                .topic("users-proto-topic")
                .schemaHandle(handle)
                .registerValidator(new ProtobufValidatorSpi())
                .build();

        byte[] jsonOk  = "{\"id\":\"u1\",\"name\":\"Alice\",\"age\":25}".getBytes();
        byte[] jsonBad = "{\"id\":123,\"name\":true}".getBytes();

        assertTrue(guard.validateBytes(jsonOk).isValid(),  "valid Proto JSON should pass");
        assertFalse(guard.validateBytes(jsonBad).isValid(), "bad Proto JSON should fail");
    }
}
