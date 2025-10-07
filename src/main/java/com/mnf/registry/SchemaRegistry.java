package com.mnf.registry;

import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;

import java.nio.file.Path;
import java.util.List;

public interface SchemaRegistry {

    int registerSchema(String topic, SchemaHandle<?> handle, Path schemaPath);

    int registerSchema(String topic, SchemaFormatEnum format, Path schemaPath);

    int getSchemaVersion(String topic, SchemaFormatEnum format);

    String getChecksum(String topic, SchemaFormatEnum format);

    String currentVersionTag(String topic, SchemaFormatEnum format);

    Path snapshotPath(String topic, SchemaFormatEnum format, int version);

    List<Path> listSnapshots(String topic, SchemaFormatEnum format);
}
