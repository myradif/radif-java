# Changelog

## 1.0.0

- First release, for the Pay with Radif API 1.0.0.
- `RadifClient` with `createPayment`, `getPayment` and `cancelPayment`, retries with the same idempotency key, and `newIdempotencyKey()`.
- `verifyMessage` checks `Radif-Signature` over the raw body and answers the event.
- `matchPayment` judges a payment against the order it should pay.
- One error family per kind of failure, all under `RadifException`.
- Java 11 or newer, no run-time dependencies.
