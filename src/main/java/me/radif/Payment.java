package me.radif;

import java.time.Instant;

/**
 * A payment of one order, the same in every API answer and in every message.
 *
 * <p>{@link #getState()} is a plain string so a state added later never breaks parsing; treat a
 * state you do not know as waiting. Fields Radif adds later are ignored. Times are UTC.
 * Never mark an order paid without {@link RadifClient#matchPayment(Payment, ExpectedPayment)}.
 */
public final class Payment {

    /** Waiting for the customer. */
    public static final String STATE_PENDING = "pending";
    /** A card payment is at the bank. Not final: read it again later. */
    public static final String STATE_PROCESSING = "processing";
    /** The money reached the business wallet. Final. */
    public static final String STATE_PAID = "paid";
    /** Canceled by the shop, or replaced by a newer payment of the order. Final. */
    public static final String STATE_CANCELED = "canceled";
    /** Fifteen minutes passed unpaid. Final. */
    public static final String STATE_EXPIRED = "expired";

    private final String id;
    private final String orderId;
    private final long amount;
    private final String currency;
    private final long amountToman;
    private final String state;
    private final String checkoutUrl;
    private final String returnUrl;
    private final String description;
    private final Instant createdAt;
    private final Instant expiresAt;
    private final Instant paidAt;
    private final String reference;

    private Payment(JsonFields fields) {
        this.id = fields.requireString("id");
        this.orderId = fields.requireString("order_id");
        this.amount = fields.requireLong("amount");
        this.currency = fields.requireString("currency");
        this.amountToman = fields.requireLong("amount_toman");
        this.state = fields.requireString("state");
        this.checkoutUrl = fields.requireString("checkout_url");
        this.returnUrl = fields.requireString("return_url");
        this.description = fields.optionalString("description");
        this.createdAt = fields.requireInstant("created_at");
        this.expiresAt = fields.requireInstant("expires_at");
        this.paidAt = fields.optionalInstant("paid_at");
        this.reference = fields.optionalString("reference");
    }

    /**
     * Reads a payment from its JSON members.
     *
     * @throws JsonException when a required member is missing or any member has the wrong type
     */
    static Payment from(JsonFields fields) {
        return new Payment(fields);
    }

    /**
     * Reads a payment from a JSON body.
     *
     * @throws JsonException when the body is not a payment
     */
    static Payment fromJson(String json) {
        return new Payment(JsonFields.parse(json));
    }

    /** The payment's id (a UUID). */
    public String getId() {
        return id;
    }

    /** The shop's order id, as sent at creation. */
    public String getOrderId() {
        return orderId;
    }

    /** The amount as sent at creation, in {@link #getCurrency()}. */
    public long getAmount() {
        return amount;
    }

    /** {@code IRT} (toman) or {@code IRR} (rial). */
    public String getCurrency() {
        return currency;
    }

    /** The amount in toman. */
    public long getAmountToman() {
        return amountToman;
    }

    /** {@code pending}, {@code processing}, {@code paid}, {@code canceled}, {@code expired}, or a state added later. */
    public String getState() {
        return state;
    }

    /** Where to send the customer to pay. */
    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    /** Where the customer returns after paying or leaving. */
    public String getReturnUrl() {
        return returnUrl;
    }

    /** The text shown on the payment page, or {@code null}. */
    public String getDescription() {
        return description;
    }

    /** When the payment was made, in UTC. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** When an unpaid payment expires, in UTC. */
    public Instant getExpiresAt() {
        return expiresAt;
    }

    /** When the payment was paid, in UTC, or {@code null}. */
    public Instant getPaidAt() {
        return paidAt;
    }

    /** Radif's tracking number of the transfer once paid, or {@code null}. */
    public String getReference() {
        return reference;
    }

    /** Whether the state is final: {@code paid}, {@code canceled} or {@code expired}. */
    public boolean isFinal() {
        return STATE_PAID.equals(state) || STATE_CANCELED.equals(state) || STATE_EXPIRED.equals(state);
    }

    @Override
    public String toString() {
        return "Payment{id=" + id + ", orderId=" + orderId + ", amount=" + amount + " " + currency
                + ", state=" + state + "}";
    }
}
