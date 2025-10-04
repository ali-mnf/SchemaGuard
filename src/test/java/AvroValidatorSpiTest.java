

import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import com.mnf.validators.AvroValidatorSpi;
import com.mnf.validators.CompatibilityPolicy;
import com.mnf.validators.ValidationResult;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

public class AvroValidatorSpiTest {

    @Test
    void validatesJsonPayloadsAgainstAvro() {
        var handle = new SchemaHandle<InputStream>("user-v1", SchemaFormatEnum.AVRO,
                new FileSchemaSource(Path.of("src/test/resources/schema/avro/user-v1.avsc"), SchemaFormatEnum.AVRO));

        var validator = new AvroValidatorSpi(CompatibilityPolicy.BACKWARD);

        byte[] ok  = "{\"id\":\"u1\",\"name\":\"Alice\"}".getBytes(StandardCharsets.UTF_8);
        byte[] bad = "{\"id\":1,\"name\":true}".getBytes(StandardCharsets.UTF_8);

        ValidationResult r1 = validator.validate(ok, handle);
        ValidationResult r2 = validator.validate(bad, handle);

        assertThat(r1.isValid()).isTrue();
        assertThat(r2.isValid()).isFalse();
    }

    @Test
    void backwardCompatibilityPassesWhenAddingOptionalField() {
        var prev = new SchemaHandle<InputStream>("user-v1", SchemaFormatEnum.AVRO,
                new FileSchemaSource(Path.of("src/test/resources/schema/avro/user-v1.avsc"), SchemaFormatEnum.AVRO));
        var next = new SchemaHandle<InputStream>("user-v2", SchemaFormatEnum.AVRO,
                new FileSchemaSource(Path.of("src/test/resources/schema/avro/user-v2-compatible.avsc"), SchemaFormatEnum.AVRO));

        var validator = new AvroValidatorSpi(CompatibilityPolicy.BACKWARD);
        var res = validator.checkCompatibility(prev, next);
        assertThat(res.isValid()).isTrue();
    }

    @Test
    void backwardCompatibilityFailsOnTypeChange() {
        var prev = new SchemaHandle<InputStream>("user-v1", SchemaFormatEnum.AVRO,
                new FileSchemaSource(Path.of("src/test/resources/schema/avro/user-v1.avsc"), SchemaFormatEnum.AVRO));
        var next = new SchemaHandle<InputStream>("user-v2", SchemaFormatEnum.AVRO,
                new FileSchemaSource(Path.of("src/test/resources/schema/avro/user-v2-breaking.avsc"), SchemaFormatEnum.AVRO));

        var validator = new AvroValidatorSpi(CompatibilityPolicy.BACKWARD);
        var res = validator.checkCompatibility(prev, next);

        assertThat(res.isValid()).isFalse();
        assertThat(res.getErrors()).isNotEmpty();
    }
}
