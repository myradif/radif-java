# Changelog

## 1.1.0

- The production address is built in: an `rdf_live_` key talks to `RadifClient.PRODUCTION_BASE_URL` without `baseUrl`; it used to be refused with `configuration`.
- `Builder.sandbox(boolean)` states the environment; a key that contradicts it is refused with `configuration`. Not set, the key decides as before.

## 1.0.0

- First release, for the Pay with Radif API 1.0.0.
- `RadifClient` with `createPayment`, `getPayment` and `cancelPayment`, retries with the same idempotency key, and `newIdempotencyKey()`.
- `verifyMessage` checks `Radif-Signature` over the raw body and answers the event.
- `matchPayment` judges a payment against the order it should pay.
- One error family per kind of failure, all under `RadifException`.
- Java 11 or newer, no run-time dependencies.
