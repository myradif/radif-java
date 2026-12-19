package me.radif;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small JSON reader and writer, enough for the API's objects, so the SDK needs no
 * run-time dependency.
 *
 * <p>Reading gives {@link Map} (insertion order kept), {@link List}, {@link String},
 * {@link Long} for every integer that fits 64 bits, {@link BigDecimal} for any other number,
 * {@link Boolean} and {@code null}. A number is never narrowed: callers that need an integer
 * refuse a {@link BigDecimal}. A duplicate object key is refused, so one body cannot be read
 * two ways.
 *
 * <p>Writing takes the same types (never {@link Double} or {@link Float}) and produces compact JSON.
 */
final class Json {

    private static final int MAX_DEPTH = 64;

    private final String text;
    private int position;
    private int depth;

    private Json(String text) {
        this.text = text;
    }

    /**
     * Parses one JSON document.
     *
     * @throws JsonException when the text is not exactly one valid JSON value
     */
    static Object parse(String text) {
        if (text == null) {
            throw new JsonException("no JSON text");
        }
        Json reader = new Json(text);
        reader.skipWhitespace();
        Object value = reader.readValue();
        reader.skipWhitespace();
        if (reader.position != text.length()) {
            throw reader.failure("unexpected text after the JSON value");
        }
        return value;
    }

    /**
     * Parses one JSON document that must be an object.
     *
     * @throws JsonException when the text is not a JSON object
     */
    @SuppressWarnings("unchecked")
    static Map<String, Object> parseObject(String text) {
        Object value = parse(text);
        if (!(value instanceof Map)) {
            throw new JsonException("the JSON value is not an object");
        }
        return (Map<String, Object>) value;
    }

    /** Writes a value made of maps, lists, strings, integral numbers, booleans and nulls. */
    static String write(Object value) {
        StringBuilder out = new StringBuilder();
        writeValue(out, value);
        return out.toString();
    }

    private Object readValue() {
        if (position >= text.length()) {
            throw failure("unexpected end of JSON");
        }
        char next = text.charAt(position);
        switch (next) {
            case '{':
                return readObject();
            case '[':
                return readArray();
            case '"':
                return readString();
            case 't':
                expectLiteral("true");
                return Boolean.TRUE;
            case 'f':
                expectLiteral("false");
                return Boolean.FALSE;
            case 'n':
                expectLiteral("null");
                return null;
            default:
                if (next == '-' || isDigit(next)) {
                    return readNumber();
                }
                throw failure("unexpected character '" + next + "'");
        }
    }

    private Map<String, Object> readObject() {
        enterNesting();
        position++;
        Map<String, Object> object = new LinkedHashMap<>();
        skipWhitespace();
        if (consumeIf('}')) {
            leaveNesting();
            return object;
        }
        while (true) {
            skipWhitespace();
            if (position >= text.length() || text.charAt(position) != '"') {
                throw failure("expected an object key");
            }
            String key = readString();
            if (object.containsKey(key)) {
                throw failure("duplicate object key \"" + key + "\"");
            }
            skipWhitespace();
            expect(':');
            skipWhitespace();
            object.put(key, readValue());
            skipWhitespace();
            if (consumeIf('}')) {
                leaveNesting();
                return object;
            }
            expect(',');
        }
    }

    private List<Object> readArray() {
        enterNesting();
        position++;
        List<Object> array = new ArrayList<>();
        skipWhitespace();
        if (consumeIf(']')) {
            leaveNesting();
            return array;
        }
        while (true) {
            skipWhitespace();
            array.add(readValue());
            skipWhitespace();
            if (consumeIf(']')) {
                leaveNesting();
                return array;
            }
            expect(',');
        }
    }

    private String readString() {
        position++;
        StringBuilder value = new StringBuilder();
        while (true) {
            if (position >= text.length()) {
                throw failure("unterminated string");
            }
            char next = text.charAt(position++);
            if (next == '"') {
                return value.toString();
            }
            if (next < 0x20) {
                throw failure("control character in a string");
            }
            if (next == '\\') {
                value.append(readEscape());
            } else {
                value.append(next);
            }
        }
    }

    private char readEscape() {
        if (position >= text.length()) {
            throw failure("unterminated escape");
        }
        char escaped = text.charAt(position++);
        switch (escaped) {
            case '"':
                return '"';
            case '\\':
                return '\\';
            case '/':
                return '/';
            case 'b':
                return '\b';
            case 'f':
                return '\f';
            case 'n':
                return '\n';
            case 'r':
                return '\r';
            case 't':
                return '\t';
            case 'u':
                return readUnicodeEscape();
            default:
                throw failure("unknown escape \\" + escaped);
        }
    }

    private char readUnicodeEscape() {
        if (position + 4 > text.length()) {
            throw failure("short unicode escape");
        }
        int codeUnit = 0;
        for (int i = 0; i < 4; i++) {
            int digit = asciiHexDigit(text.charAt(position++));
            if (digit < 0) {
                throw failure("invalid unicode escape");
            }
            codeUnit = codeUnit * 16 + digit;
        }
        return (char) codeUnit;
    }

    private Object readNumber() {
        int start = position;
        consumeIf('-');
        if (consumeIf('0')) {
            if (position < text.length() && isDigit(text.charAt(position))) {
                throw failure("leading zero in a number");
            }
        } else {
            requireDigits();
        }
        boolean integral = true;
        if (consumeIf('.')) {
            integral = false;
            requireDigits();
        }
        if (position < text.length() && (text.charAt(position) == 'e' || text.charAt(position) == 'E')) {
            integral = false;
            position++;
            if (!consumeIf('+')) {
                consumeIf('-');
            }
            requireDigits();
        }
        String literal = text.substring(start, position);
        if (integral) {
            try {
                return Long.parseLong(literal);
            } catch (NumberFormatException outsideLongRange) {
                return toBigDecimal(literal);
            }
        }
        return toBigDecimal(literal);
    }

    private BigDecimal toBigDecimal(String literal) {
        try {
            return new BigDecimal(literal);
        } catch (NumberFormatException unrepresentable) {
            throw failure("number out of range");
        }
    }

    private void requireDigits() {
        int start = position;
        while (position < text.length() && isDigit(text.charAt(position))) {
            position++;
        }
        if (position == start) {
            throw failure("expected a digit");
        }
    }

    private void expectLiteral(String literal) {
        if (!text.startsWith(literal, position)) {
            throw failure("expected " + literal);
        }
        position += literal.length();
    }

    private void expect(char expected) {
        if (!consumeIf(expected)) {
            throw failure("expected '" + expected + "'");
        }
    }

    private boolean consumeIf(char expected) {
        if (position < text.length() && text.charAt(position) == expected) {
            position++;
            return true;
        }
        return false;
    }

    private void skipWhitespace() {
        while (position < text.length()) {
            char next = text.charAt(position);
            if (next != ' ' && next != '\t' && next != '\n' && next != '\r') {
                return;
            }
            position++;
        }
    }

    private void enterNesting() {
        if (++depth > MAX_DEPTH) {
            throw failure("JSON nested too deeply");
        }
    }

    private void leaveNesting() {
        depth--;
    }

    private static int asciiHexDigit(char character) {
        if (character >= '0' && character <= '9') {
            return character - '0';
        }
        if (character >= 'a' && character <= 'f') {
            return character - 'a' + 10;
        }
        if (character >= 'A' && character <= 'F') {
            return character - 'A' + 10;
        }
        return -1;
    }

    private static boolean isDigit(char character) {
        return character >= '0' && character <= '9';
    }

    private JsonException failure(String reason) {
        return new JsonException(reason + " at offset " + position);
    }

    private static void writeValue(StringBuilder out, Object value) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String) {
            writeString(out, (String) value);
        } else if (value instanceof Long || value instanceof Integer) {
            out.append(value);
        } else if (value instanceof BigDecimal) {
            out.append(((BigDecimal) value).toString());
        } else if (value instanceof Boolean) {
            out.append(value);
        } else if (value instanceof Map) {
            writeObject(out, (Map<?, ?>) value);
        } else if (value instanceof List) {
            writeArray(out, (List<?>) value);
        } else {
            throw new JsonException("cannot write a " + value.getClass().getSimpleName() + " as JSON");
        }
    }

    private static void writeObject(StringBuilder out, Map<?, ?> object) {
        out.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : object.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            writeString(out, String.valueOf(entry.getKey()));
            out.append(':');
            writeValue(out, entry.getValue());
        }
        out.append('}');
    }

    private static void writeArray(StringBuilder out, List<?> array) {
        out.append('[');
        for (int i = 0; i < array.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            writeValue(out, array.get(i));
        }
        out.append(']');
    }

    private static void writeString(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                case '\b':
                    out.append("\\b");
                    break;
                case '\f':
                    out.append("\\f");
                    break;
                default:
                    if (character < 0x20) {
                        out.append(String.format("\\u%04x", (int) character));
                    } else {
                        out.append(character);
                    }
            }
        }
        out.append('"');
    }
}
