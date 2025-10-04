package com.mnf.web.dto;

import com.mnf.SchemaFormatEnum;

public record RegisterSchemaRequest(String topic, SchemaFormatEnum format, String schemaPath) {}

