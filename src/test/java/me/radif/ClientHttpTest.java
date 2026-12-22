package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ClientHttpTest {

    private static final String PENDING = Json.write(
            ConformanceKit.object(ConformanceKit.file("payments.json").get("payments")).get("pending"));
    private static final String BUSY = "{\"error\":{\"code\":\"service_busy\",\"message\":\"busy\"}}";
    private static final String NOT_FOUND = "{\"error\":{\"code\":\"not_found\",\"message\":\"resource not found\"}}";

    @Test
    void createSendsEveryHeaderAndTheBody() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(201, PENDING))) {
            Payment payment = server.clientBuilder().build().createPayment(CreatePaymentParams.builder()
                    .orderId("1042")
                    .amount(1250000)
                    .currency("IRR")
                    .returnUrl("https://shop.example/radif/return?order=1042")
                    .description("سفارش \"1042\"")
                    .build(), "key-for-order-1042");

            assertEquals("pending", payment.getState());
            ScriptedServer.ReceivedRequest request = server.received().get(0);
            assertEquals("POST", request.method);
            assertEquals("/api/v1/shop/payments", request.rawPath);
            assertEquals("Bearer " + ScriptedServer.API_KEY, request.header("Authorization"));
            assertEquals("application/json", request.header("Accept"));
            assertEquals("en", request.header("Accept-Language"));
            assertEquals("application/json", request.header("Content-Type"));
            assertEquals("key-for-order-1042", request.header("Idempotency-Key"));
            assertTrue(Pattern.matches("radif-java/1\\.1\\.0 \\(Java [^)]+\\)", request.header("User-Agent")),
                    request.header("User-Agent"));

            Map<String, Object> body = Json.parseObject(request.body);
            assertEquals("1042", body.get("order_id"));
            assertEquals(1250000L, body.get("amount"));
            assertEquals("IRR", body.get("currency"));
            assertEquals("https://shop.example/radif/return?order=1042", body.get("return_url"));
            assertEquals("سفارش \"1042\"", body.get("description"));
        }
    }

    @Test
    void createLeavesOutAMissingDescription() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(201, PENDING))) {
            server.clientBuilder().build().createPayment(CreatePaymentParams.builder()
                    .orderId("1042").amount(50000).currency("IRT").returnUrl("https://shop.example/r").build(),
                    "key-for-order-1042");
            assertFalse(Json.parseObject(server.received().get(0).body).containsKey("description"));
        }
    }

    @Test
    void readAndCancelEscapeTheIdAndSendNoCreateHeaders() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(200, PENDING))) {
            RadifClient client = server.clientBuilder().build();
            client.getPayment("a/b c?d#é");
            client.cancelPayment("6f0b2a8e-3c55-4d43-9a49-2d3f6a9a8a10");

            ScriptedServer.ReceivedRequest read = server.received().get(0);
            assertEquals("GET", read.method);
            assertEquals("/api/v1/shop/payments/a%2Fb%20c%3Fd%23%C3%A9", read.rawPath);
            assertEquals("Bearer " + ScriptedServer.API_KEY, read.header("Authorization"));
            assertEquals(null, read.header("Idempotency-Key"));

            ScriptedServer.ReceivedRequest cancel = server.received().get(1);
            assertEquals("POST", cancel.method);
            assertEquals("/api/v1/shop/payments/6f0b2a8e-3c55-4d43-9a49-2d3f6a9a8a10/cancel", cancel.rawPath);
            assertEquals("en", cancel.header("Accept-Language"));
        }
    }

    @Test
    void aTrailingSlashOnTheBaseUrlIsDropped() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(200, PENDING))) {
            RadifClient client = server.clientBuilder().baseUrl(server.baseUrl() + "/").build();
            client.getPayment("p1");
            assertEquals("/api/v1/shop/payments/p1", server.received().get(0).rawPath);
        }
    }

    @Test
    void createIsRetriedOn503WithTheSameKey() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(503, BUSY),
                ScriptedServer.answer(503, BUSY), ScriptedServer.answer(201, PENDING))) {
            Payment payment = server.clientBuilder().build().createPayment(params(), "retry-key-123");

            assertEquals("pending", payment.getState());
            assertEquals(3, server.received().size());
            for (ScriptedServer.ReceivedRequest request : server.received()) {
                assertEquals("retry-key-123", request.header("Idempotency-Key"));
                assertEquals(server.received().get(0).body, request.body);
            }
        }
    }

    @Test
    void retriesStopAtMaxRetries() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(503, BUSY))) {
            ServerException raised = assertThrows(ServerException.class,
                    () -> server.clientBuilder().maxRetries(2).build().getPayment("p1"));
            assertEquals("service_busy", raised.getCode());
            assertEquals(3, server.received().size());
        }
    }

    @Test
    void retriesWaitTheBackoffBetweenAttempts() throws Exception {
        List<Duration> waits = new ArrayList<>();
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(429,
                "{\"error\":{\"code\":\"rate_limited\",\"message\":\"too many requests\"}}"),
                ScriptedServer.answer(504, ""), ScriptedServer.answer(200, PENDING))) {
            server.clientBuilder().sleeper(waits::add).build().getPayment("p1");
            assertEquals(2, waits.size());
            assertBetween(waits.get(0), 500, 625);
            assertBetween(waits.get(1), 1000, 1250);
        }
    }

    @Test
    void aClientErrorOtherThan429IsNotRetried() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(404, NOT_FOUND))) {
            NotFoundException raised = assertThrows(NotFoundException.class,
                    () -> server.clientBuilder().build().getPayment("missing"));
            assertEquals("not_found", raised.getCode());
            assertEquals(1, server.received().size());
        }
    }

    @Test
    void aNonJsonGatewayErrorIsAServerErrorWithCodeUnknown() throws Exception {
        try (ScriptedServer server = new ScriptedServer(
                ScriptedServer.answer(502, "<html><body>502 Bad Gateway</body></html>"))) {
            ServerException raised = assertThrows(ServerException.class,
                    () -> server.clientBuilder().maxRetries(0).build().getPayment("p1"));
            assertEquals("unknown", raised.getCode());
            assertEquals(502, raised.getStatus());
        }
    }

    @Test
    void anUnlistedStatusRaisesTheBaseError() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(418, "teapot"))) {
            RadifException raised = assertThrows(RadifException.class,
                    () -> server.clientBuilder().build().getPayment("p1"));
            assertEquals(RadifException.class, raised.getClass());
            assertEquals("unknown", raised.getCode());
            assertEquals(1, server.received().size());
        }
    }

    @Test
    void aStatusWithNoFamilyRaisesTheBaseErrorWithTheBodysCode() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(405,
                "{\"error\":{\"code\":\"method_not_allowed\",\"message\":\"method not allowed\"}}"))) {
            RadifException raised = assertThrows(RadifException.class,
                    () -> server.clientBuilder().build().getPayment("p1"));
            assertEquals(RadifException.class, raised.getClass());
            assertEquals("method_not_allowed", raised.getCode());
            assertEquals(405, raised.getStatus());
        }
    }

    @Test
    void aSuccessThatIsNotAPaymentIsRefused() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(200, "{\"id\":1}"))) {
            RadifException raised = assertThrows(RadifException.class,
                    () -> server.clientBuilder().build().getPayment("p1"));
            assertEquals("invalid_response", raised.getCode());
            assertEquals(0, raised.getStatus());
        }
    }

    @Test
    void createIsRetriedAfterAConnectionFailureWithTheSameKey() throws Exception {
        try (RawHttpServer server = new RawHttpServer(1, RawHttpServer.Fault.DROP, PENDING)) {
            Payment payment = rawClient(server).build().createPayment(params(), "dropped-key-1");

            assertEquals("pending", payment.getState());
            assertEquals(2, server.connections());
            assertEquals(List.of("dropped-key-1"), server.idempotencyKeys());
        }
    }

    @Test
    void aConnectionFailureAfterEveryRetrySaysToResendTheSameKey() throws Exception {
        try (RawHttpServer server = new RawHttpServer(Integer.MAX_VALUE, RawHttpServer.Fault.DROP, PENDING)) {
            ConnectionException raised = assertThrows(ConnectionException.class,
                    () -> rawClient(server).maxRetries(2).build().createPayment(params(), "dropped-key-2"));

            // JDK 11's HttpClient resends once on its own when a connection closes before any
            // answer; JDK 16 and later do not.
            assertTrue(server.connections() == 3 || server.connections() == 4,
                    "connections: " + server.connections());
            assertEquals(0, raised.getStatus());
            assertEquals("connection_failed", raised.getCode());
            assertTrue(raised.getMessage().contains("same idempotency key"), raised.getMessage());
            assertFalse(raised.getMessage().contains(ScriptedServer.API_KEY));
        }
    }

    @Test
    void aBodyCutOffWhileReadingIsRetriedWithTheSameKey() throws Exception {
        try (RawHttpServer server = new RawHttpServer(1, RawHttpServer.Fault.CUT_BODY, PENDING)) {
            Payment payment = rawClient(server).build().createPayment(params(), "cut-body-key-1");

            assertEquals("pending", payment.getState());
            assertEquals(2, server.connections());
            assertEquals(List.of("cut-body-key-1", "cut-body-key-1"), server.idempotencyKeys());
        }
    }

    @Test
    void aBodyCutOffOnEveryAttemptEndsAsAConnectionFailure() throws Exception {
        try (RawHttpServer server = new RawHttpServer(Integer.MAX_VALUE, RawHttpServer.Fault.CUT_BODY, PENDING)) {
            ConnectionException raised = assertThrows(ConnectionException.class,
                    () -> rawClient(server).maxRetries(1).build().getPayment("p1"));
            assertEquals("connection_failed", raised.getCode());
            assertEquals(2, server.connections());
        }
    }

    @Test
    void theTimeoutCoversABodyThatStallsAndTheAttemptIsRetried() throws Exception {
        try (RawHttpServer server = new RawHttpServer(Integer.MAX_VALUE, RawHttpServer.Fault.STALL_BODY, PENDING)) {
            RadifClient client = rawClient(server).timeout(Duration.ofMillis(300)).maxRetries(1).build();
            long started = System.nanoTime();

            ConnectionException raised = assertThrows(ConnectionException.class, () -> client.getPayment("p1"));

            long elapsedMillis = (System.nanoTime() - started) / 1_000_000;
            assertEquals("connection_failed", raised.getCode());
            assertEquals(2, server.connections());
            assertTrue(elapsedMillis >= 600 && elapsedMillis < 5_000, elapsedMillis + " ms");
        }
    }

    @Test
    void aRedirectIsNotFollowedAndTheKeyNeverReachesTheOtherHost() throws Exception {
        try (RawHttpServer otherHost = new RawHttpServer(0, RawHttpServer.Fault.DROP, PENDING);
                ScriptedServer server = new ScriptedServer(ScriptedServer.answer(302, ""))) {
            server.redirectTo(otherHost.baseUrl() + "/shop/payments/p1");
            RadifException raised = assertThrows(RadifException.class,
                    () -> server.clientBuilder().build().getPayment("p1"));

            assertEquals(RadifException.class, raised.getClass());
            assertEquals(302, raised.getStatus());
            assertEquals(1, server.received().size());
            assertEquals(0, otherHost.connections());
            assertTrue(otherHost.authorizations().isEmpty());
        }
    }

    @Test
    void anEmptyOrDotPaymentIdIsRefusedBeforeAnyRequest() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(200, PENDING))) {
            RadifClient client = server.clientBuilder().build();
            for (String badId : Arrays.asList(null, "", ".", "..")) {
                ValidationException readRefused = assertThrows(ValidationException.class, () -> client.getPayment(badId));
                assertEquals("payment_id_invalid", readRefused.getCode());
                assertEquals(0, readRefused.getStatus());
                ValidationException cancelRefused = assertThrows(ValidationException.class,
                        () -> client.cancelPayment(badId));
                assertEquals("payment_id_invalid", cancelRefused.getCode());
            }
            assertEquals(0, server.received().size());
            client.getPayment("...");
            assertEquals("/api/v1/shop/payments/...", server.received().get(0).rawPath);
        }
    }

    @Test
    void aTestKeyDefaultsToTheSandbox() {
        assertEquals("https://api-stage.radif.me/api/v1", new RadifClient(ScriptedServer.API_KEY).baseUrl());
    }

    @Test
    void aLiveKeyDefaultsToProductionAndRefusesTheSandbox() {
        String liveKey = "rdf_live_" + "y".repeat(43);
        assertEquals("https://api.myradif.com/api/v1", new RadifClient(liveKey).baseUrl());
        RadifException refused = assertThrows(RadifException.class,
                () -> RadifClient.builder(liveKey).sandbox(true).build());
        assertEquals(RadifException.class, refused.getClass());
        assertEquals("configuration", refused.getCode());
        assertEquals(0, refused.getStatus());
        assertTrue(refused.getMessage().contains("drop sandbox(true)"), refused.getMessage());
        assertFalse(refused.getMessage().contains(liveKey));
        RadifClient.builder(liveKey).baseUrl("https://radif.invalid/api/v1").build();
    }

    @Test
    void aMalformedKeyIsRefusedWithoutEchoingIt() {
        for (String badKey : Arrays.asList("rdf_test_abc\n", "rdf_test_abc\r", "rdf_test_abc ", " rdf_test_abc",
                "rdf_test_", "rdf_live_ab:cd", "RDF_TEST_abc")) {
            RadifException refused = assertThrows(RadifException.class, () -> new RadifClient(badKey));
            assertEquals("configuration", refused.getCode());
            assertEquals(0, refused.getStatus());
            assertFalse(refused.getMessage().contains("abc"), refused.getMessage());
        }
    }

    @Test
    void aTimeoutOfZeroOrLessIsAConfigurationError() {
        for (Duration badTimeout : Arrays.asList(Duration.ZERO, Duration.ofSeconds(-1), null)) {
            RadifException refused = assertThrows(RadifException.class,
                    () -> RadifClient.builder(ScriptedServer.API_KEY).timeout(badTimeout));
            assertEquals("configuration", refused.getCode());
            assertEquals(0, refused.getStatus());
        }
    }

    @Test
    void aKeyWithoutEitherPrefixIsRefused() {
        RadifException refused = assertThrows(RadifException.class, () -> new RadifClient("sk_live_secret-value"));
        assertEquals("configuration", refused.getCode());
        assertEquals(0, refused.getStatus());
        assertFalse(refused.getMessage().contains("secret-value"));
        assertEquals("configuration", assertThrows(RadifException.class, () -> new RadifClient(null)).getCode());
    }

    @Test
    void anIdempotencyKeyOfAnotherShapeIsRefusedBeforeAnyRequest() throws Exception {
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(201, PENDING))) {
            RadifClient client = server.clientBuilder().build();
            for (String badKey : Arrays.asList(null, "", "short77", "has space1", "x".repeat(65), "k\u00e9y-12345")) {
                ValidationException refused = assertThrows(ValidationException.class,
                        () -> client.createPayment(params(), badKey));
                assertEquals("idempotency_key_invalid", refused.getCode());
                assertEquals(0, refused.getStatus());
            }
            assertEquals(0, server.received().size());
            client.createPayment(params(), "A_b-1234");
            client.createPayment(params(), "x".repeat(64));
            assertEquals(2, server.received().size());
        }
    }

    @Test
    void newIdempotencyKeyIs32RandomAlphanumerics() {
        String first = RadifClient.newIdempotencyKey();
        assertTrue(Pattern.matches("[A-Za-z0-9]{32}", first), first);
        assertNotEquals(first, RadifClient.newIdempotencyKey());
    }

    @Test
    void theBackoffDoublesFromHalfASecondUpToEightSecondsWithAtMostAQuarterOfJitter() {
        for (int i = 0; i < 200; i++) {
            assertBetween(RetryPolicy.delayBeforeRetry(1), 500, 625);
            assertBetween(RetryPolicy.delayBeforeRetry(2), 1000, 1250);
            assertBetween(RetryPolicy.delayBeforeRetry(3), 2000, 2500);
            assertBetween(RetryPolicy.delayBeforeRetry(4), 4000, 5000);
            assertBetween(RetryPolicy.delayBeforeRetry(5), 8000, 10000);
            assertBetween(RetryPolicy.delayBeforeRetry(9), 8000, 10000);
        }
    }

    private static void assertBetween(Duration actual, long lowMillis, long highMillis) {
        assertTrue(actual.toMillis() >= lowMillis && actual.toMillis() <= highMillis, actual.toString());
    }

    private static RadifClient.Builder rawClient(RawHttpServer server) {
        return RadifClient.builder(ScriptedServer.API_KEY).baseUrl(server.baseUrl()).sleeper(duration -> { });
    }

    private static CreatePaymentParams params() {
        return CreatePaymentParams.builder()
                .orderId("1042")
                .amount(1250000)
                .currency("IRR")
                .returnUrl("https://shop.example/radif/return?order=1042")
                .build();
    }
}
