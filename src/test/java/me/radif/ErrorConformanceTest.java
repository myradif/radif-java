package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

class ErrorConformanceTest {

    private static final Map<String, Class<? extends RadifException>> FAMILIES = Map.of(
            "authentication", AuthenticationException.class,
            "permission", PermissionException.class,
            "not_found", NotFoundException.class,
            "conflict", ConflictException.class,
            "validation", ValidationException.class,
            "rate_limit", RateLimitException.class,
            "server", ServerException.class);

    @TestFactory
    Stream<DynamicTest> everyAnswerRaisesItsFamilyAndCode() {
        List<Map<String, Object>> cases = ConformanceKit.cases(ConformanceKit.file("errors.json"));
        assertFalse(cases.isEmpty());
        return cases.stream().map(errorCase -> DynamicTest.dynamicTest(
                errorCase.get("status") + " " + errorCase.get("code"), () -> assertCase(errorCase)));
    }

    private static void assertCase(Map<String, Object> errorCase) throws Exception {
        int status = ((Long) errorCase.get("status")).intValue();
        String body = errorCase.containsKey("raw_body")
                ? (String) errorCase.get("raw_body")
                : Json.write(errorCase.get("body"));
        try (ScriptedServer server = new ScriptedServer(ScriptedServer.answer(status, body))) {
            RadifClient client = server.clientBuilder().maxRetries(1).build();
            RadifException raised = assertThrows(RadifException.class,
                    () -> client.createPayment(params(), "same-key-0001"));

            assertEquals(FAMILIES.get(errorCase.get("kind")), raised.getClass());
            assertEquals(errorCase.get("code"), raised.getCode());
            assertEquals(status, raised.getStatus());
            assertFalse(raised.getMessage().isEmpty());

            boolean retryable = (Boolean) errorCase.get("retryable");
            assertEquals(retryable ? 2 : 1, server.received().size());
            for (ScriptedServer.ReceivedRequest request : server.received()) {
                assertEquals("same-key-0001", request.header("Idempotency-Key"));
            }

            if (errorCase.containsKey("body")) {
                Map<String, Object> error = ConformanceKit.object(ConformanceKit.object(errorCase.get("body")).get("error"));
                assertEquals(error.get("message"), raised.getMessage());
                Map<String, Object> fields = ConformanceKit.object(error.get("fields"));
                if (fields != null) {
                    assertEquals(fields.keySet(), raised.getFields().keySet());
                    for (Map.Entry<String, Object> field : fields.entrySet()) {
                        Map<String, Object> firstReason = ConformanceKit.object(((List<?>) field.getValue()).get(0));
                        FieldError raisedReason = raised.getFields().get(field.getKey()).get(0);
                        assertEquals(firstReason.get("code"), raisedReason.getCode());
                        assertEquals(firstReason.get("message"), raisedReason.getMessage());
                    }
                } else {
                    assertTrue(raised.getFields().isEmpty());
                }
            }
        }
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
