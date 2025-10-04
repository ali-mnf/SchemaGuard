package com.mnf.validators;

public enum CompatibilityPolicy {

    BACKWARD,   // new schema must read old data (common default)
    FORWARD,    // old schema must read new data
    FULL        // both backward AND forward
}
