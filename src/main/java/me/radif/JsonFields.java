package me.radif;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * Typed, strict access to the members of one parsed JSON object.
 *
 * <p>Nothing is coerced: a string member must be a JSON string and an integer member a JSON
 * integer that fits 64 bits. A required member that is absent, null or of another type is
 * refused with a {@link JsonException}. An optional member may be absent or null.
 */
final class JsonFields {

    private final Map<String, Object> object;

    JsonFields(Map<String, Object> object) {
        this.object = object;
    }

    static JsonFields parse(String json) {
        return new JsonFields(Json.parseObject(json));
    }

    String requireString(String name) {
        Object value = require(name);
        if (!(value instanceof String)) {
            throw wrongType(name, "a string");
        }
        return (String) value;
    }

    String optionalString(String name) {
        Object value = object.get(name);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String)) {
            throw wrongType(name, "a string");
        }
        return (String) value;
    }

    long requireLong(String name) {
        Object value = require(name);
        if (!(value instanceof Long)) {
            throw wrongType(name, "a 64-bit integer");
        }
        return (Long) value;
    }

    Instant requireInstant(String name) {
        return toInstant(name, requireString(name));
    }

    Instant optionalInstant(String name) {
        String value = optionalString(name);
        return value == null ? null : toInstant(name, value);
    }

    @SuppressWarnings("unchecked")
    JsonFields requireObject(String name) {
        Object value = require(name);
        if (!(value instanceof Map)) {
            throw wrongType(name, "an object");
        }
        return new JsonFields((Map<String, Object>) value);
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> optionalObjectMap(String name) {
        Object value = object.get(name);
        if (value == null) {
            return null;
        }
        if (!(value instanceof Map)) {
            throw wrongType(name, "an object");
        }
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    List<Object> optionalArray(String name) {
        Object value = object.get(name);
        if (value == null) {
            return null;
        }
        if (!(value instanceof List)) {
            throw wrongType(name, "an array");
        }
        return (List<Object>) value;
    }

    private Object require(String name) {
        Object value = object.get(name);
        if (value == null) {
            throw new JsonException("\"" + name + "\" is missing or null");
        }
        return value;
    }

    private static Instant toInstant(String name, String value) {
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException notADateTime) {
            throw new JsonException("\"" + name + "\" is not an RFC 3339 date-time");
        }
    }

    private static JsonException wrongType(String name, String expected) {
        return new JsonException("\"" + name + "\" is not " + expected);
    }
}
