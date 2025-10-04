

import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import com.mnf.validators.*;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

public class ValidatorCompatibilityCheckerTest {

    @Test
    void checksJsonCompatibilityViaValidators() {
        var checker = new ValidatorCompatibilityChecker()
                .register(new JsonSchemaValidatorSpi());

        var prev = new SchemaHandle<InputStream>("users-v1", SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(Path.of("src/test/resources/schema/json/user-v1.json"), SchemaFormatEnum.JSON_SCHEMA));
        var next = new SchemaHandle<InputStream>("users-v2", SchemaFormatEnum.JSON_SCHEMA,
                new FileSchemaSource(Path.of("src/test/resources/schema/json/user-v2-narrowing.json"), SchemaFormatEnum.JSON_SCHEMA));

        var res = checker.check(prev, next);
        assertThat(res.isValid()).isFalse();
    }

    @Test
    void checksAvroCompatibilityViaValidators() {
        var checker = new ValidatorCompatibilityChecker()
                .register(new AvroValidatorSpi(CompatibilityPolicy.BACKWARD));

        var prev = new SchemaHandle<InputStream>("user-v1", SchemaFormatEnum.AVRO,
                new FileSchemaSource(Path.of("src/test/resources/schema/avro/user-v1.avsc"), SchemaFormatEnum.AVRO));
        var next = new SchemaHandle<InputStream>("user-v2", SchemaFormatEnum.AVRO,
                new FileSchemaSource(Path.of("src/test/resources/schema/avro/user-v2-compatible.avsc"), SchemaFormatEnum.AVRO));

        var res = checker.check(prev, next);
        assertThat(res.isValid()).isTrue();
    }
}
