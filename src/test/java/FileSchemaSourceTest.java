
import com.mnf.FileSchemaSource;
import com.mnf.SchemaFormatEnum;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class FileSchemaSourceTest {

    @Test
    void throwsIfFileMissing() {
        FileSchemaSource src = new FileSchemaSource(Path.of("no/such/file.json"), SchemaFormatEnum.JSON_SCHEMA);
        assertThatThrownBy(src::open).isInstanceOf(IOException.class);
    }
}
