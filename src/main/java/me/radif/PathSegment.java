package me.radif;

import java.nio.charset.StandardCharsets;

/** Percent-encodes a value as one URL path segment (RFC 3986): only unreserved characters stay as they are. */
final class PathSegment {

    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

    private PathSegment() {
    }

    static String escape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (byte octet : value.getBytes(StandardCharsets.UTF_8)) {
            char character = (char) (octet & 0xFF);
            if (isUnreserved(character)) {
                escaped.append(character);
            } else {
                escaped.append('%').append(HEX_DIGITS[(octet >> 4) & 0xF]).append(HEX_DIGITS[octet & 0xF]);
            }
        }
        return escaped.toString();
    }

    private static boolean isUnreserved(char character) {
        return (character >= 'A' && character <= 'Z') || (character >= 'a' && character <= 'z')
                || (character >= '0' && character <= '9')
                || character == '-' || character == '.' || character == '_' || character == '~';
    }
}
