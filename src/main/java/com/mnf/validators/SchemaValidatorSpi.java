package com.mnf.validators;

import com.mnf.SchemaFormatEnum;
import com.mnf.SchemaHandle;

public interface SchemaValidatorSpi<T> {

    SchemaFormatEnum format();

    ValidationResult validate(byte[] payload, SchemaHandle<T> schema);

    default ValidationResult checkCompatibility(SchemaHandle<T> previous, SchemaHandle<T> next) {
        return ValidationResult.ok();
    }


}
