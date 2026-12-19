package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Creates, reads and cancels one payment in the real sandbox. Runs only when
 * {@code RADIF_SANDBOX_KEY} (an {@code rdf_test_} key) and {@code RADIF_SANDBOX_RETURN_URL}
 * (https on the test website's approved domain) are set; {@code RADIF_SANDBOX_BASE_URL}
 * overrides the sandbox URL.
 */
@EnabledIfEnvironmentVariable(named = "RADIF_SANDBOX_KEY", matches = ".+")
@EnabledIfEnvironmentVariable(named = "RADIF_SANDBOX_RETURN_URL", matches = ".+")
class LiveSandboxTest {

    @Test
    void aPaymentIsCreatedReadAndCanceled() {
        RadifClient client = RadifClient.builder(System.getenv("RADIF_SANDBOX_KEY"))
                .baseUrl(System.getenv("RADIF_SANDBOX_BASE_URL"))
                .build();
        String orderId = "sdk-java-" + System.currentTimeMillis();
        String idempotencyKey = RadifClient.newIdempotencyKey();
        CreatePaymentParams params = CreatePaymentParams.builder()
                .orderId(orderId)
                .amount(10000)
                .currency("IRT")
                .returnUrl(System.getenv("RADIF_SANDBOX_RETURN_URL"))
                .description("Java SDK live test")
                .build();

        Payment created = client.createPayment(params, idempotencyKey);
        assertEquals("pending", created.getState());

        Payment read = client.getPayment(created.getId());
        PaymentMatch match = RadifClient.matchPayment(read,
                new ExpectedPayment(created.getId(), orderId, 10000, "IRT"));
        assertEquals(PaymentVerdict.WAITING, match.getVerdict());

        assertEquals("canceled", client.cancelPayment(created.getId()).getState());
    }
}
