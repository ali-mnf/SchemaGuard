# SchemaGuard

SchemaGuard is a lightweight Java library for schema validation, versioning, and compatibility checks across JSON, Avro, and Protobuf formats.  
It helps ensure data consistency and backward compatibility in message-driven and event-based systems.

## Features
- ✅ JSON Schema validation via `networknt` validator
- ✅ Avro schema compatibility and validation
- ✅ Protobuf descriptor and validation support
- ✅ File-based schema registry
- ✅ Integration with Spring Boot for REST-based schema management
- ✅ JUnit 5 test suite with AssertJ

## Quick Start
```java
SchemaHandle<InputStream> handle = new SchemaHandle<>(
    "users-v1",
    SchemaFormatEnum.JSON_SCHEMA,
    new FileSchemaSource(Path.of("schema/json/user-v1.json"), SchemaFormatEnum.JSON_SCHEMA)
);

SchemaGuard<InputStream> guard = SchemaGuard.builder()
    .topic("users-topic")
    .schemaHandle(handle)
    .registerValidator(new JsonSchemaValidatorSpi())
    .build();

ValidationResult result = guard.validate("{ \"id\": \"u1\", \"name\": \"Alice\", \"age\": 25 }");
System.out.println("Valid: " + result.isValid());
