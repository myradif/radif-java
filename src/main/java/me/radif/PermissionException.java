package me.radif;

import java.util.List;
import java.util.Map;

/** The website may not take payments at the moment (403). */
public class PermissionException extends RadifException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status  the HTTP status
     * @param code    the stable error code
     * @param message the error for people
     * @param fields  the refused fields, if any
     */
    public PermissionException(int status, String code, String message, Map<String, List<FieldError>> fields) {
        super(status, code, message, fields);
    }
}
