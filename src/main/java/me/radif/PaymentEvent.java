package me.radif;

import java.time.Instant;

/**
 * A verified message about a payment, as {@link RadifClient#verifyMessage} answers it.
 *
 * <p>Handle each {@link #getId()} once: the same event may arrive more than once. Then read the
 * payment with {@link RadifClient#getPayment(String)} and act on what it says.
 */
public final class PaymentEvent {

    /** The payment became paid. */
    public static final String TYPE_PAID = "payment.paid";
    /** The payment was canceled, or replaced by a newer payment of its order. */
    public static final String TYPE_CANCELED = "payment.canceled";
    /** The payment expired unpaid. */
    public static final String TYPE_EXPIRED = "payment.expired";

    private final String id;
    private final String type;
    private final Instant createdAt;
    private final Payment payment;

    private PaymentEvent(JsonFields fields) {
        this.id = fields.requireString("id");
        this.type = fields.requireString("type");
        this.createdAt = fields.requireInstant("created_at");
        this.payment = Payment.from(fields.requireObject("data"));
    }

    /**
     * Reads an event from a JSON body.
     *
     * @throws JsonException when the body is not an event
     */
    static PaymentEvent fromJson(String json) {
        return new PaymentEvent(JsonFields.parse(json));
    }

    /** The event's id, equal to the {@code Radif-Event-Id} header. */
    public String getId() {
        return id;
    }

    /** {@code payment.paid}, {@code payment.canceled}, {@code payment.expired}, or a type added later. */
    public String getType() {
        return type;
    }

    /** When the event happened, in UTC. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** The payment as it was when the event was sent. */
    public Payment getPayment() {
        return payment;
    }
}
