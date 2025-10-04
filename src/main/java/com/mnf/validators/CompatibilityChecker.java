package com.mnf.validators;

import com.mnf.SchemaFormatEnum;

import java.nio.file.Path;

public interface CompatibilityChecker {

    ValidationResult check(Path previousSchema, Path nextSchema, SchemaFormatEnum format);

}
