import com.mnf.SchemaFormatEnum;
import com.mnf.registry.FileBasedSchemaRegistry;
import com.mnf.validators.CompatibilityChecker;
import com.mnf.validators.ValidationResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;

public class FileBasedSchemaRegistryTest {

    @TempDir Path tmp;

    @Test
    void registersAndBumpsVersionAndPersists() throws Exception {
        Path dataDir = tmp.resolve("data");
        Path schemaRoot = tmp.resolve("schema");
        Files.createDirectories(schemaRoot.resolve("json"));

        // fake checker: always ok
        CompatibilityChecker okChecker = (prev, next, fmt) -> ValidationResult.ok();

        FileBasedSchemaRegistry reg = new FileBasedSchemaRegistry(okChecker, dataDir, schemaRoot);

        Path v1 = Path.of("src/test/resources/schema/json/user-v1.json");
        int ver1 = reg.registerSchema("users", SchemaFormatEnum.JSON_SCHEMA, v1);
        assertThat(ver1).isEqualTo(1);
        assertThat(reg.getSchemaVersion("users", SchemaFormatEnum.JSON_SCHEMA)).isEqualTo(1);

        // unchanged -> no bump
        int same = reg.registerSchema("users", SchemaFormatEnum.JSON_SCHEMA, v1);
        assertThat(same).isEqualTo(1);

        // checker that always fails -> ensure we reject incompatible bump
        FileBasedSchemaRegistry regWithFail = new FileBasedSchemaRegistry(
                (prev, next, fmt) -> ValidationResult.fail(java.util.List.of("boom")),
                dataDir, schemaRoot
        );

        Path v2 = Path.of("src/test/resources/schema/json/user-v2-narrowing.json"); // make sure this file exists
        assertThatThrownBy(() -> regWithFail.registerSchema("users", SchemaFormatEnum.JSON_SCHEMA, v2))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Schema compatibility failed");
    }

    @Test
    void listsSnapshotsNewestFirst() throws Exception {
        Path dataDir = tmp.resolve("data");
        Path schemaRoot = tmp.resolve("schema");
        Files.createDirectories(schemaRoot.resolve("json"));

        FileBasedSchemaRegistry reg = new FileBasedSchemaRegistry(/*checker*/ null, dataDir, schemaRoot);

        Path v1 = Path.of("src/test/resources/schema/json/user-v1.json");
        reg.registerSchema("users", SchemaFormatEnum.JSON_SCHEMA, v1);

        // create a slightly modified copy so checksum changes and version bumps
        Path v1copy = tmp.resolve("user-temp.json");
        Files.copy(v1, v1copy);
        Files.writeString(v1copy, Files.readString(v1copy) + " "); // tiny change -> different checksum
        reg.registerSchema("users", SchemaFormatEnum.JSON_SCHEMA, v1copy);

        var snapshots = reg.listSnapshots("users", SchemaFormatEnum.JSON_SCHEMA);
        assertThat(snapshots).hasSize(2);
        assertThat(snapshots.get(0).getFileName().toString()).contains("-v2.");
        assertThat(snapshots.get(1).getFileName().toString()).contains("-v1.");
    }
}
