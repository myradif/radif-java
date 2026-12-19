package me.radif;

import java.util.List;
import java.util.Map;

/** The request conflicts with the payment's or the order's state, or reuses an idempotency key for another body (409). */
public class ConflictException extends RadifException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status  the HTTP status
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields, if any
     */
    public ConflictException(int status, String code, String message, Map<String, List<FieldError>> fields) {
        super(status, code, message, fields);
    }
}
