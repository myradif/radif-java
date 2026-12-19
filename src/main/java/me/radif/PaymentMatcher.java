package me.radif;

import java.util.ArrayList;
import java.util.List;

/** Judges a payment against what the order expects, strictly, as the WooCommerce plugin does. */
final class PaymentMatcher {

    private PaymentMatcher() {
    }

    static PaymentMatch match(Payment payment, ExpectedPayment expected) {
        List<String> mismatchedFields = mismatchedFields(payment, expected);
        if (!mismatchedFields.isEmpty()) {
            return new PaymentMatch(PaymentVerdict.MISMATCH, mismatchedFields);
        }
        return new PaymentMatch(verdictOfState(payment.getState()), mismatchedFields);
    }

    private static List<String> mismatchedFields(Payment payment, ExpectedPayment expected) {
        List<String> mismatched = new ArrayList<>();
        if (!expected.getPaymentId().equals(payment.getId())) {
            mismatched.add("id");
        }
        if (!expected.getOrderId().equals(payment.getOrderId())) {
            mismatched.add("order_id");
        }
        if (expected.getAmount() != payment.getAmount()) {
            mismatched.add("amount");
        }
        if (!expected.getCurrency().equals(payment.getCurrency())) {
            mismatched.add("currency");
        }
        if (payment.getState() == null) {
            mismatched.add("state");
        }
        return mismatched;
    }

    private static PaymentVerdict verdictOfState(String state) {
        switch (state) {
            case Payment.STATE_PAID:
                return PaymentVerdict.PAID;
            case Payment.STATE_CANCELED:
                return PaymentVerdict.CANCELED;
            case Payment.STATE_EXPIRED:
                return PaymentVerdict.EXPIRED;
            default:
                return PaymentVerdict.WAITING;
        }
    }
}
