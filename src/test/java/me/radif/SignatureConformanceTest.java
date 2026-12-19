package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class SignatureConformanceTest {

    private static final Map<String, Object> KIT = ConformanceKit.file("signatures.json");
    private static final String SECRET = (String) KIT.get("secret");
    private static final Duration TOLERANCE = Duration.ofSeconds((Long) KIT.get("tolerance_seconds"));

    @TestFactory
    Stream<DynamicTest> everyCaseVerifiesOrIsRefusedForItsReason() {
        List<Map<String, Object>> cases = ConformanceKit.cases(KIT);
        assertFalse(cases.isEmpty());
        return cases.stream().map(signatureCase -> DynamicTest.dynamicTest((String) signatureCase.get("name"),
                () -> assertCase(signatureCase)));
    }

    @Test
    void anyOfSeveralV1SignaturesMayMatch() {
        Map<String, Object> valid = ConformanceKit.cases(KIT).get(0);
        String header = (String) valid.get("header");
        String rotated = header.replace("v1=", "v1=" + "0".repeat(64) + ",v1=");
        PaymentEvent event = verify(valid, rotated);
        assertEquals("payment.paid", event.getType());
    }

    @Test
    void aNullHeaderIsMalformed() {
        Map<String, Object> valid = ConformanceKit.cases(KIT).get(0);
        SignatureVerificationException refused = assertThrows(SignatureVerificationException.class,
                () -> verify(valid, null));
        assertEquals(SignatureVerificationException.Reason.MALFORMED, refused.getReason());
    }

    @Test
    void aSignedBodyThatIsNotAnEventIsRefused() throws Exception {
        String body = "{\"hello\":\"world\"}";
        long sentAt = 1765792992L;
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update((sentAt + ".").getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte octet : mac.doFinal(body.getBytes(StandardCharsets.UTF_8))) {
            hex.append(String.format("%02x", octet));
        }
        SignatureVerificationException refused = assertThrows(SignatureVerificationException.class,
                () -> RadifClient.verifyMessage(body.getBytes(StandardCharsets.UTF_8), "t=" + sentAt + ",v1=" + hex,
                        SECRET, optionsAt(sentAt)));
        assertEquals(SignatureVerificationException.Reason.MISMATCH, refused.getReason());
    }

    @Test
    void anEmptySecretIsRefusedBeforeAnythingIsChecked() throws Exception {
        String body = (String) ConformanceKit.cases(KIT).get(0).get("body");
        long sentAt = 1765792992L;
        String header = "t=" + sentAt + ",v1=" + signatureWithEmptyKey(sentAt, body);
        for (String emptySecret : Arrays.asList("", null)) {
            SignatureVerificationException refused = assertThrows(SignatureVerificationException.class,
                    () -> RadifClient.verifyMessage(body.getBytes(StandardCharsets.UTF_8), header, emptySecret,
                            optionsAt(sentAt)));
            assertEquals(SignatureVerificationException.Reason.SECRET_MISSING, refused.getReason());
            assertEquals("signature_secret_missing", refused.getCode());
        }
    }

    /**
     * HMAC pads its key with zero bytes to the block size, so a one-zero-byte key gives the same
     * signature as an empty one, which {@code SecretKeySpec} refuses to hold.
     */
    private static String signatureWithEmptyKey(long sentAt, String body) throws Exception {
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(new byte[1], "HmacSHA256"));
        mac.update((sentAt + ".").getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte octet : mac.doFinal(body.getBytes(StandardCharsets.UTF_8))) {
            hex.append(String.format("%02x", octet));
        }
        return hex.toString();
    }

    private static void assertCase(Map<String, Object> signatureCase) {
        String expect = (String) signatureCase.get("expect");
        String header = (String) signatureCase.get("header");
        if (expect.equals("valid")) {
            PaymentEvent event = verify(signatureCase, header);
            Map<String, Object> body = Json.parseObject((String) signatureCase.get("body"));
            assertEquals(body.get("id"), event.getId());
            assertEquals(body.get("type"), event.getType());
            assertEquals(Instant.parse((String) body.get("created_at")), event.getCreatedAt());
            assertEquals(ConformanceKit.object(body.get("data")).get("id"), event.getPayment().getId());
            assertEquals(ConformanceKit.object(body.get("data")).get("description"),
                    event.getPayment().getDescription());
            return;
        }
        SignatureVerificationException refused = assertThrows(SignatureVerificationException.class,
                () -> verify(signatureCase, header));
        assertEquals(expectedReason(expect), refused.getReason());
        assertEquals(0, refused.getStatus());
    }

    private static PaymentEvent verify(Map<String, Object> signatureCase, String header) {
        byte[] rawBody = ((String) signatureCase.get("body")).getBytes(StandardCharsets.UTF_8);
        return RadifClient.verifyMessage(rawBody, header, SECRET, optionsAt((Long) signatureCase.get("now")));
    }

    private static VerifyOptions optionsAt(long epochSecond) {
        return VerifyOptions.defaults()
                .withTolerance(TOLERANCE)
                .withClock(Clock.fixed(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC));
    }

    private static SignatureVerificationException.Reason expectedReason(String expect) {
        switch (expect) {
            case "stale":
                return SignatureVerificationException.Reason.STALE;
            case "mismatch":
                return SignatureVerificationException.Reason.MISMATCH;
            case "malformed":
                return SignatureVerificationException.Reason.MALFORMED;
            default:
                throw new IllegalArgumentException("unknown expectation " + expect);
        }
    }
}
