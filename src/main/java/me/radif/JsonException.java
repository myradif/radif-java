package me.radif;

/** A JSON text that is not valid JSON, or a JSON value that is not the shape the SDK needs. */
final class JsonException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    JsonException(String message) {
        super(message);
    }
}
