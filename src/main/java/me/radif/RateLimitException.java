package me.radif;

import java.util.List;
import java.util.Map;

/** Too many calls; wait and retry (429). */
public class RateLimitException extends RadifException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status  the HTTP status
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields, if any
     */
    public RateLimitException(int status, String code, String message, Map<String, List<FieldError>> fields) {
        super(status, code, message, fields);
    }
}
