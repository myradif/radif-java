package me.radif;

import java.util.Objects;

/** What the shop's order expects a payment to be, for {@link RadifClient#matchPayment}. */
public final class ExpectedPayment {

    private final String paymentId;
    private final String orderId;
    private final long amount;
    private final String currency;

    /**
     * @param paymentId the payment id the order stored when it was created
     * @param orderId   the order's id
     * @param amount    the order total
     * @param currency  {@code IRT} or {@code IRR}
     */
    public ExpectedPayment(String paymentId, String orderId, long amount, String currency) {
        this.paymentId = Objects.requireNonNull(paymentId, "paymentId");
        this.orderId = Objects.requireNonNull(orderId, "orderId");
        this.amount = amount;
        this.currency = Objects.requireNonNull(currency, "currency");
    }

    /** The payment id the order stored. */
    public String getPaymentId() {
        return paymentId;
    }

    /** The order's id. */
    public String getOrderId() {
        return orderId;
    }

    /** The order total. */
    public long getAmount() {
        return amount;
    }

    /** {@code IRT} or {@code IRR}. */
    public String getCurrency() {
        return currency;
    }
}
