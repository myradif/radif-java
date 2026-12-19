package me.radif;

/** What a payment means for the order it was matched against. */
public enum PaymentVerdict {
    /** The payment is this order's and is paid: mark the order paid. */
    PAID("paid"),
    /** The payment is this order's and was canceled. */
    CANCELED("canceled"),
    /** The payment is this order's and expired unpaid. */
    EXPIRED("expired"),
    /** The payment is this order's and not final, or its state is unknown: change nothing. */
    WAITING("waiting"),
    /** The payment is not this order's: never act on it. */
    MISMATCH("mismatch");

    private final String value;

    PaymentVerdict(String value) {
        this.value = value;
    }

    /** The verdict's name in the conformance kit, such as {@code paid}. */
    public String value() {
        return value;
    }

    @Override
    public String toString() {
        return value;
    }
}
