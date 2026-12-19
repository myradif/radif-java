package me.radif;

import java.util.List;
import java.util.Map;

/** Radif or a gateway failed (5xx). The outcome of a create is unknown: send it again with the same idempotency key. */
public class ServerException extends RadifException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status  the HTTP status
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields, if any
     */
    public ServerException(int status, String code, String message, Map<String, List<FieldError>> fields) {
        super(status, code, message, fields);
    }
}
