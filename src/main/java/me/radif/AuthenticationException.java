package me.radif;

import java.util.List;
import java.util.Map;

/** The key is missing, unknown, revoked or made for another environment (401). */
public class AuthenticationException extends RadifException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status  the HTTP status
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields, if any
     */
    public AuthenticationException(int status, String code, String message, Map<String, List<FieldError>> fields) {
        super(status, code, message, fields);
    }
}
