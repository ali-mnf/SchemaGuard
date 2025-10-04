

import com.google.protobuf.Descriptors;
import com.mnf.ProtoSupport;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@Disabled("Enable after descriptor generation.")
public class ProtoSupportTest {

    @Test
    void findsDescriptorByFullName() throws Exception {
        Path desc = Path.of("src/test/resources/schema/proto/user.desc");
        try (InputStream in = Files.newInputStream(desc)) {
            Descriptors.Descriptor d = ProtoSupport.findDescriptor(in, "com.mnf.proto.UserCreated");
            assertThat(d.getFullName()).isEqualTo("com.mnf.proto.UserCreated");
            assertThat(d.findFieldByNumber(1).getName()).isEqualTo("id");
        }
    }
}
