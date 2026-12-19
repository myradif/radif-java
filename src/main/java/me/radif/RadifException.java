package me.radif;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The base of every error the SDK raises for an API answer, a failed connection or a message
 * that does not verify.
 *
 * <p>Catch a subclass to handle one family: {@link AuthenticationException} (401),
 * {@link PermissionException} (403), {@link NotFoundException} (404),
 * {@link ConflictException} (409), {@link ValidationException} (400, 422),
 * {@link RateLimitException} (429), {@link ServerException} (5xx),
 * {@link ConnectionException} (no answer) and {@link SignatureVerificationException}.
 * Branch on {@link #getCode()}, never on the message.
 */
public class RadifException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** The code of an answer whose body is not the documented error JSON. */
    public static final String UNKNOWN_CODE = "unknown";

    /** The code of a client built from a key with neither prefix, or an {@code rdf_live_} key with no base URL. */
    public static final String CONFIGURATION_CODE = "configuration";

    /** The code of a {@code 2xx} answer whose body is not the documented JSON. */
    public static final String INVALID_RESPONSE_CODE = "invalid_response";

    private final int status;
    private final String code;
    private final transient Map<String, List<FieldError>> fields;

    /**
     * @param status  the HTTP status, or 0 when there was no answer
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields of a validation error; empty otherwise
     */
    public RadifException(int status, String code, String message, Map<String, List<FieldError>> fields) {
        this(status, code, message, fields, null);
    }

    /**
     * @param status  the HTTP status, or 0 when there was no answer
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields of a validation error; empty otherwise
     * @param cause   the underlying failure, if any
     */
    public RadifException(int status, String code, String message, Map<String, List<FieldError>> fields,
            Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
        this.fields = fields == null ? Collections.emptyMap() : Collections.unmodifiableMap(fields);
    }

    /** The HTTP status of the answer, or 0 when there was no answer. */
    public int getStatus() {
        return status;
    }

    /** The stable error code, such as {@code shop_key_invalid}, or {@code unknown}. */
    public String getCode() {
        return code;
    }

    /** With {@code validation_failed}, the refused fields and why; empty otherwise. */
    public Map<String, List<FieldError>> getFields() {
        return fields;
    }
}
