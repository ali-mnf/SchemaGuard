
import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import com.mnf.validators.JsonSchemaValidatorSpi;
import com.mnf.validators.ValidationResult;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

public class JsonSchemaValidatorSpiTest {

    @Test
    void validatesValidAndInvalidJson() {
        Path schemaPath = Path.of("src/test/resources/schema/json/user-v1.json");
        var handle = new SchemaHandle<InputStream>("users-v1", SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(schemaPath, SchemaFormatEnum.JSON_SCHEMA));

        var validator = new JsonSchemaValidatorSpi();

        var ok = """
                 { "id":"u1", "name":"Alice", "age":25 }
                 """.getBytes();
        var bad = """
                  { "id":"u2", "name":"Bob" }
                  """.getBytes();

        ValidationResult r1 = validator.validate(ok, handle);
        ValidationResult r2 = validator.validate(bad, handle);

        assertThat(r1.isValid()).isTrue();
        assertThat(r2.isValid()).isFalse();
        assertThat(r2.getErrors()).isNotEmpty();
    }

    @Test
    void detectsBackwardIncompatibility() {
        var prev = new SchemaHandle<InputStream>("users-v1", SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(Path.of("src/test/resources/schema/json/user-v1.json"), SchemaFormatEnum.JSON_SCHEMA));
        var next = new SchemaHandle<InputStream>("users-v2", SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(Path.of("src/test/resources/schema/json/user-v2-narrowing.json"), SchemaFormatEnum.JSON_SCHEMA));

        var validator = new JsonSchemaValidatorSpi();
        var res = validator.checkCompatibility(prev, next);

        assertThat(res.isValid()).isFalse();
        assertThat(res.getErrors().toString()).contains("New required properties");
    }
}
