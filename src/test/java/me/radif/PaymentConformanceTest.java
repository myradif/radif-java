package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class PaymentConformanceTest {

    private static final Map<String, Object> PAYMENTS =
            ConformanceKit.object(ConformanceKit.file("payments.json").get("payments"));

    @TestFactory
    Stream<DynamicTest> everyBodyParsesWithEveryField() {
        assertFalse(PAYMENTS.isEmpty());
        return PAYMENTS.entrySet().stream().map(entry -> DynamicTest.dynamicTest(entry.getKey(), () -> {
            Map<String, Object> body = ConformanceKit.object(entry.getValue());
            Payment payment = Payment.fromJson(Json.write(body));
            assertEquals(body.get("id"), payment.getId());
            assertEquals(body.get("order_id"), payment.getOrderId());
            assertEquals(body.get("amount"), payment.getAmount());
            assertEquals(body.get("currency"), payment.getCurrency());
            assertEquals(body.get("amount_toman"), payment.getAmountToman());
            assertEquals(body.get("state"), payment.getState());
            assertEquals(body.get("checkout_url"), payment.getCheckoutUrl());
            assertEquals(body.get("return_url"), payment.getReturnUrl());
            assertEquals(body.get("description"), payment.getDescription());
            assertEquals(Instant.parse((String) body.get("created_at")), payment.getCreatedAt());
            assertEquals(Instant.parse((String) body.get("expires_at")), payment.getExpiresAt());
            assertEquals(body.get("paid_at") == null ? null : Instant.parse((String) body.get("paid_at")),
                    payment.getPaidAt());
            assertEquals(body.get("reference"), payment.getReference());
        }));
    }

    @Test
    void anUnknownStateStaysItsStringAndIsNotFinal() {
        Payment payment = Payment.fromJson(Json.write(PAYMENTS.get("unknown_state_and_fields")));
        assertEquals("on_hold", payment.getState());
        assertFalse(payment.isFinal());
    }

    @Test
    void aPaidPaymentIsFinal() {
        Payment payment = Payment.fromJson(Json.write(PAYMENTS.get("paid")));
        assertTrue(payment.isFinal());
        assertEquals(Instant.parse("2026-12-15T10:03:11Z"), payment.getPaidAt());
    }

    @Test
    void aPendingPaymentHasNoPaidTimeOrReference() {
        Payment payment = Payment.fromJson(Json.write(PAYMENTS.get("pending")));
        assertNull(payment.getPaidAt());
        assertNull(payment.getReference());
    }
}
