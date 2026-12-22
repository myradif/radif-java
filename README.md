# Radif Java SDK

> **In a nutshell:** take payments for online orders with Pay with Radif from a Java 11+ server. Create a payment, send the customer to its page, verify the signed message Radif sends, and read the payment before you mark the order paid. No run-time dependencies.

## Install

Maven:

```xml
<dependency>
  <groupId>me.radif</groupId>
  <artifactId>radif-java</artifactId>
  <version>1.1.0</version>
</dependency>
```

Gradle: `implementation("me.radif:radif-java:1.1.0")`.

## Production and sandbox

The client talks to production, `https://api.myradif.com/api/v1` (`RadifClient.PRODUCTION_BASE_URL`), with an `rdf_live_` key. The sandbox, `https://api-stage.radif.me/api/v1` (`RadifClient.SANDBOX_BASE_URL`), holds test money and a mock bank and takes only `rdf_test_` keys. To get a test website, email Radif with your business and your test domain. Radif sends you an `rdf_test_` key and its `rdf_sig_` message secret.

The key picks the environment on its own. To state it, call `sandbox(true)` (or `false`) on the builder:

```java
RadifClient radif = RadifClient.builder(System.getenv("RADIF_API_KEY"))
        .sandbox(true)
        .build();
```

A key that contradicts it (an `rdf_live_` key with `sandbox(true)`, or an `rdf_test_` key with `sandbox(false)`) is refused with `configuration`, so a test key never reaches production by mistake.

Keep the key and the secret on your server. The SDK never logs them and never follows a redirect, so the key never goes to another host. A key with a trailing newline or space is refused when the client is built.

## Create a payment and redirect

```java
import me.radif.*;

RadifClient radif = new RadifClient(System.getenv("RADIF_API_KEY"));

String idempotencyKey = RadifClient.newIdempotencyKey();
order.saveRadifIdempotencyKey(idempotencyKey);

Payment payment = radif.createPayment(CreatePaymentParams.builder()
        .orderId("1042")
        .amount(1_250_000)
        .currency("IRR")
        .returnUrl("https://shop.example/radif/return?order=1042")
        .description("Order 1042")
        .build(), idempotencyKey);

order.saveRadifPaymentId(payment.getId());
response.sendRedirect(payment.getCheckoutUrl());
```

Store the idempotency key before you call. When the outcome is unknown (a `ConnectionException` or a `ServerException`), call `createPayment` again with the same key: Radif answers the payment it already made.

## Handle a message

Verify the signature over the raw body as received, never a re-serialised one. Then read the payment and match it to the order. A servlet:

```java
protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
    byte[] rawBody = request.getInputStream().readAllBytes();
    PaymentEvent event;
    try {
        event = RadifClient.verifyMessage(rawBody, request.getHeader("Radif-Signature"),
                System.getenv("RADIF_MESSAGE_SECRET"));
    } catch (SignatureVerificationException refused) {
        response.setStatus(400);
        return;
    }

    if (!events.firstTimeSeen(event.getId())) {
        response.setStatus(200);
        return;
    }

    Order order = orders.byRadifPaymentId(event.getPayment().getId());
    Payment payment = radif.getPayment(order.radifPaymentId());
    PaymentMatch match = RadifClient.matchPayment(payment, new ExpectedPayment(
            order.radifPaymentId(), order.id(), order.total(), order.currency()));
    if (match.getVerdict() == PaymentVerdict.PAID) {
        order.markPaid(payment.getReference());
    }
    response.setStatus(200);
}
```

In Spring, take the body as `@RequestBody byte[] rawBody`. Answer any `2xx` within ten seconds; the same event may arrive more than once.

`matchPayment` gives `PAID`, `CANCELED`, `EXPIRED`, `WAITING` or `MISMATCH`. Only `PAID` marks an order paid. A state the SDK does not know is `WAITING`.

## Errors

Every error extends `RadifException`, which carries `getStatus()`, `getCode()`, `getMessage()` and, for validation, `getFields()`. Branch on the code, never on the message.

The table reads one row per family.

| Exception | When | Retried by the SDK |
| --- | --- | --- |
| `ValidationException` | 400 `validation_failed` (see `getFields()`), 422 `shop_return_url`; `idempotency_key_invalid` and `payment_id_invalid` (an empty id, `.` or `..`) before any request | No |
| `AuthenticationException` | 401 `shop_key_invalid`, `shop_key_environment` | No |
| `PermissionException` | 403 `shop_site_inactive` | No |
| `NotFoundException` | 404 `not_found` | No |
| `ConflictException` | 409 `idempotency_conflict`, `shop_order_processing`, `shop_payment_processing`, `shop_payment_final` | No |
| `RateLimitException` | 429 `rate_limited` | Yes |
| `ServerException` | 500, 502, 503, 504 and other 5xx | 500, 502, 503 and 504 |
| `ConnectionException` | `connection_failed`: no answer after every retry | Yes |
| `SignatureVerificationException` | `signature_secret_missing` (an empty secret), `signature_malformed`, `signature_stale`, `signature_mismatch` (also a signed body that is not an event) | Not a call |
| `RadifException` itself | `configuration` (a malformed key, a timeout of zero or less, or a key that contradicts `sandbox`), `invalid_response` (a 2xx that is not a payment), a redirect (3xx), or a status with no family | No |

A body that is not Radif's error JSON still raises its status's family, with the code `unknown`. Errors the SDK raises itself have status 0.

## Options

The table reads one row per option.

| Builder method | Default |
| --- | --- |
| `sandbox(boolean)` | Not set: the key decides, production for `rdf_live_`, the sandbox for `rdf_test_` |
| `baseUrl(String)` | Not set. Another API address; wins over `sandbox` and the key |
| `timeout(Duration)` | 30 seconds per attempt, the answer's whole body included |
| `maxRetries(int)` | 2, after 0.5 s and then 1 s (further retries double up to 8 s), with up to 25% jitter |
| `httpClient(HttpClient)` | A new `java.net.http.HttpClient` that never follows redirects. One you pass in must not follow them either. |

## Development

```sh
mvn test
```

The tests read the shared conformance kit from `conformance/`. The live sandbox test creates, reads and cancels one payment. It runs only when `RADIF_SANDBOX_KEY` and `RADIF_SANDBOX_RETURN_URL` (https on the test website's approved domain) are both set; `RADIF_SANDBOX_BASE_URL` overrides the sandbox URL.

## License

MIT. See [LICENSE](LICENSE).
