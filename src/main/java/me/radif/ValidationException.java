package me.radif;

import java.util.List;
import java.util.Map;

/** Radif refused the request; {@link #getFields()} names the refused fields when there are any (400, 422). */
public class ValidationException extends RadifException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status  the HTTP status
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields, if any
     */
    public ValidationException(int status, String code, String message, Map<String, List<FieldError>> fields) {
        super(status, code, message, fields);
    }
}
