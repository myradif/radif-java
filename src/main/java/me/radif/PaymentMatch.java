package me.radif;

import java.util.Collections;
import java.util.List;

/** The verdict of matching a payment to an order, and the fields that differ. */
public final class PaymentMatch {

    private final PaymentVerdict verdict;
    private final List<String> mismatchedFields;

    PaymentMatch(PaymentVerdict verdict, List<String> mismatchedFields) {
        this.verdict = verdict;
        this.mismatchedFields = Collections.unmodifiableList(mismatchedFields);
    }

    /** What the payment means for the order. */
    public PaymentVerdict getVerdict() {
        return verdict;
    }

    /** The payment fields that differ, in the order id, order_id, amount, currency, state; empty unless the verdict is mismatch. */
    public List<String> getMismatchedFields() {
        return mismatchedFields;
    }
}
