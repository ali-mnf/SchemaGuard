

import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import com.mnf.validators.ProtobufValidatorSpi;
import com.mnf.validators.ValidationResult;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@Disabled("Enable after generating descriptor: protoc --include_imports --descriptor_set_out=src/test/resources/schema/proto/user.desc src/test/proto/user.proto")
public class ProtobufValidatorSpiTest {

    @Test
    void validatesJsonAndBinary() {
        var handle = new SchemaHandle<InputStream>("com.mnf.proto.UserCreated", SchemaFormatEnum.PROTOBUF,
                new FileSchemaSource(Path.of("src/test/resources/schema/proto/user.desc"), SchemaFormatEnum.PROTOBUF));

        var validator = new ProtobufValidatorSpi();

        byte[] ok  = "{\"id\":\"u1\",\"name\":\"Alice\",\"age\":25}".getBytes(StandardCharsets.UTF_8);
        byte[] bad = "{\"id\":123,\"name\":true}".getBytes(StandardCharsets.UTF_8);

        ValidationResult r1 = validator.validate(ok, handle);
        ValidationResult r2 = validator.validate(bad, handle);

        assertThat(r1.isValid()).isTrue();
        assertThat(r2.isValid()).isFalse();
    }
}
