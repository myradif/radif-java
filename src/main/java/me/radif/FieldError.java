package me.radif;

import java.util.Objects;

/** One reason Radif refused a field of a request, as listed in a validation error's {@code fields}. */
public final class FieldError {

    private final String code;
    private final String message;

    /**
     * @param code    the stable reason, such as {@code amount_invalid}
     * @param message the reason for people, in the language the SDK asked for
     */
    public FieldError(String code, String message) {
        this.code = code;
        this.message = message;
    }

    /** The stable reason, such as {@code amount_invalid}. Branch on this. */
    public String getCode() {
        return code;
    }

    /** The reason for people. It may change between releases. */
    public String getMessage() {
        return message;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof FieldError)) {
            return false;
        }
        FieldError that = (FieldError) other;
        return Objects.equals(code, that.code) && Objects.equals(message, that.message);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code, message);
    }

    @Override
    public String toString() {
        return code + ": " + message;
    }
}
