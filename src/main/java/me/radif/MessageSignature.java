package me.radif;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Verifies a {@code Radif-Signature} header over a message's raw body.
 *
 * <p>The header is split on commas; each part is trimmed and split at its first {@code =}. Only
 * {@code t} and every {@code v1} are kept. The expected signature is the lower-case hex
 * HMAC-SHA256, keyed with the secret, of {@code <t>.} followed by the raw body, compared with
 * each {@code v1} in constant time over the bytes of the hex text.
 */
final class MessageSignature {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();

    private MessageSignature() {
    }

    static PaymentEvent verify(byte[] rawBody, String signatureHeader, String secret, VerifyOptions options) {
        if (secret == null || secret.isEmpty()) {
            throw new SignatureVerificationException(SignatureVerificationException.Reason.SECRET_MISSING,
                    "The message secret is empty; set it before verifying messages.");
        }
        if (rawBody == null) {
            throw new IllegalArgumentException("rawBody must not be null");
        }
        ParsedHeader header = ParsedHeader.parse(signatureHeader);
        long now = options.getClock().instant().getEpochSecond();
        if (Math.abs(now - header.timestamp) > options.getTolerance().getSeconds()) {
            throw new SignatureVerificationException(SignatureVerificationException.Reason.STALE,
                    "The message's time is too far from the clock.");
        }
        byte[] expected = expectedSignature(secret, header.timestamp, rawBody);
        if (!anyMatches(expected, header.signatures)) {
            throw new SignatureVerificationException(SignatureVerificationException.Reason.MISMATCH,
                    "No signature matches the message body.");
        }
        try {
            return PaymentEvent.fromJson(new String(rawBody, StandardCharsets.UTF_8));
        } catch (JsonException notAnEvent) {
            throw new SignatureVerificationException(SignatureVerificationException.Reason.MISMATCH,
                    "The message is signed but is not a payment event: " + notAnEvent.getMessage());
        }
    }

    private static boolean anyMatches(byte[] expected, List<String> signatures) {
        boolean matched = false;
        for (String signature : signatures) {
            matched |= MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8));
        }
        return matched;
    }

    private static byte[] expectedSignature(String secret, long timestamp, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return lowerCaseHex(mac.doFinal(rawBody)).getBytes(StandardCharsets.UTF_8);
        } catch (NoSuchAlgorithmException | InvalidKeyException unavailable) {
            throw new IllegalStateException("HMAC-SHA256 is not available", unavailable);
        }
    }

    private static String lowerCaseHex(byte[] bytes) {
        char[] hex = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            hex[i * 2] = HEX_DIGITS[(bytes[i] >> 4) & 0xF];
            hex[i * 2 + 1] = HEX_DIGITS[bytes[i] & 0xF];
        }
        return new String(hex);
    }

    private static final class ParsedHeader {

        private final long timestamp;
        private final List<String> signatures;

        private ParsedHeader(long timestamp, List<String> signatures) {
            this.timestamp = timestamp;
            this.signatures = signatures;
        }

        static ParsedHeader parse(String header) {
            String timestampText = null;
            List<String> signatures = new ArrayList<>();
            for (String part : (header == null ? "" : header).split(",", -1)) {
                String trimmed = part.trim();
                int separator = trimmed.indexOf('=');
                if (separator < 0) {
                    continue;
                }
                String name = trimmed.substring(0, separator);
                String value = trimmed.substring(separator + 1);
                if (name.equals("t")) {
                    timestampText = value;
                } else if (name.equals("v1")) {
                    signatures.add(value);
                }
            }
            if (timestampText == null || signatures.isEmpty()) {
                throw malformed();
            }
            return new ParsedHeader(parseTimestamp(timestampText), signatures);
        }

        private static long parseTimestamp(String text) {
            if (text.isEmpty() || !text.chars().allMatch(character -> character >= '0' && character <= '9')) {
                throw malformed();
            }
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException tooLarge) {
                throw malformed();
            }
        }

        private static SignatureVerificationException malformed() {
            return new SignatureVerificationException(SignatureVerificationException.Reason.MALFORMED,
                    "The Radif-Signature header needs an integer t and at least one v1.");
        }
    }
}
