
import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;
import org.junit.jupiter.api.Test;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

public class SchemaHandleTest {

    @Test
    void cacheKeyFormatsNicely() {
        SchemaHandle<InputStream> h = new SchemaHandle<>("users-v1", SchemaFormatEnum.JSON_SCHEMA,
                InputStream::nullInputStream);
        assertThat(h.cacheKey(null)).isEqualTo("JSON_SCHEMA:users-v1");
        assertThat(h.cacheKey("abc")).isEqualTo("JSON_SCHEMA:users-v1:abc");
    }
}
