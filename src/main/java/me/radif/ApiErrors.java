package me.radif;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns an API answer that is not a success into the error of its status's family.
 *
 * <p>The documented body is {@code {"error":{"code","message","fields"?}}}. Any other body still
 * gives its status's family, with the code {@link RadifException#UNKNOWN_CODE}.
 */
final class ApiErrors {

    private ApiErrors() {
    }

    static boolean isRetryable(int status) {
        return status == 429 || status == 500 || status == 502 || status == 503 || status == 504;
    }

    static RadifException fromAnswer(int status, String body) {
        ErrorBody error = ErrorBody.parse(status, body);
        if (status == 400 || status == 422) {
            return new ValidationException(status, error.code, error.message, error.fields);
        }
        if (status == 401) {
            return new AuthenticationException(status, error.code, error.message, error.fields);
        }
        if (status == 403) {
            return new PermissionException(status, error.code, error.message, error.fields);
        }
        if (status == 404) {
            return new NotFoundException(status, error.code, error.message, error.fields);
        }
        if (status == 409) {
            return new ConflictException(status, error.code, error.message, error.fields);
        }
        if (status == 429) {
            return new RateLimitException(status, error.code, error.message, error.fields);
        }
        if (status >= 500 && status <= 599) {
            return new ServerException(status, error.code, error.message, error.fields);
        }
        return new RadifException(status, error.code, error.message, error.fields);
    }

    private static final class ErrorBody {

        private final String code;
        private final String message;
        private final Map<String, List<FieldError>> fields;

        private ErrorBody(String code, String message, Map<String, List<FieldError>> fields) {
            this.code = code;
            this.message = message;
            this.fields = fields;
        }

        static ErrorBody parse(int status, String body) {
            try {
                JsonFields error = JsonFields.parse(body).requireObject("error");
                return new ErrorBody(error.requireString("code"), error.requireString("message"),
                        parseFields(error.optionalObjectMap("fields")));
            } catch (JsonException undocumentedBody) {
                return new ErrorBody(RadifException.UNKNOWN_CODE,
                        "Radif answered HTTP " + status + " with a body that is not an API error.", null);
            }
        }

        private static Map<String, List<FieldError>> parseFields(Map<String, Object> fieldsObject) {
            Map<String, List<FieldError>> fields = new LinkedHashMap<>();
            if (fieldsObject == null) {
                return fields;
            }
            for (Map.Entry<String, Object> field : fieldsObject.entrySet()) {
                List<FieldError> reasons = new ArrayList<>();
                if (field.getValue() instanceof List) {
                    for (Object reason : (List<?>) field.getValue()) {
                        if (reason instanceof Map) {
                            @SuppressWarnings("unchecked")
                            JsonFields reasonFields = new JsonFields((Map<String, Object>) reason);
                            reasons.add(new FieldError(reasonFields.optionalString("code"),
                                    reasonFields.optionalString("message")));
                        }
                    }
                }
                fields.put(field.getKey(), reasons);
            }
            return fields;
        }
    }
}
