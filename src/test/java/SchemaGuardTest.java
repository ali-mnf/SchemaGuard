import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaGuard;
import com.mnf.SchemaHandle;
import com.mnf.validators.JsonSchemaValidatorSpi;
import com.mnf.validators.ValidationResult;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

public class SchemaGuardTest {

    private static Path resource(String cpPath) {
        try {
            URL url = Objects.requireNonNull(
                    SchemaGuardTest.class.getClassLoader().getResource(cpPath),
                    "Missing test resource: " + cpPath
            );
            return Paths.get(url.toURI());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void validatesSingleAndBatchAndHeaders() {

        Path schemaPath = resource("schema/json/user-v1.json");


        SchemaHandle<InputStream> handle = new SchemaHandle<>(
                "users-v1",
                SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(Path.of("src/test/resources/schema/json/user-v1.json"),
                        SchemaFormatEnum.JSON_SCHEMA)
        );

        SchemaGuard<InputStream> guard = SchemaGuard.<InputStream>builder()
                .topic("users-topic")
                .schemaHandle(handle)
                .registerValidator(new JsonSchemaValidatorSpi())
                .build();


        String ok  = "{ \"id\":\"u1\", \"name\":\"Alice\", \"age\":25 }";
        String bad = "{ \"id\":\"u2\", \"name\":\"Bob\" }";

        assertThat(guard.validate(ok).isValid()).isTrue();
        assertThat(guard.validate(bad).isValid()).isFalse();

        List<ValidationResult> batch = guard.validateBatchStrings(List.of(ok, bad, ok));
        assertThat(batch).hasSize(3);
        assertThat(batch.get(0).isValid()).isTrue();
        assertThat(batch.get(1).isValid()).isFalse();
        assertThat(batch.get(2).isValid()).isTrue();

        var headers = guard.metadataHeaders();
        assertThat(headers).containsKeys("schemaguard-version", "schemaguard-format");
    }
}
