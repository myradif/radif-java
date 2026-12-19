package me.radif;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * What {@link RadifClient#createPayment(CreatePaymentParams, String)} asks for: one order's
 * payment. Build it with {@link #builder()}.
 */
public final class CreatePaymentParams {

    private final String orderId;
    private final long amount;
    private final String currency;
    private final String returnUrl;
    private final String description;

    private CreatePaymentParams(Builder builder) {
        this.orderId = Objects.requireNonNull(builder.orderId, "orderId");
        this.amount = builder.amount;
        this.currency = Objects.requireNonNull(builder.currency, "currency");
        this.returnUrl = Objects.requireNonNull(builder.returnUrl, "returnUrl");
        this.description = builder.description;
    }

    /** Starts a new set of parameters. */
    public static Builder builder() {
        return new Builder();
    }

    /** The shop's order id: 1–64 characters of {@code A-Z a-z 0-9 . _ -}. */
    public String getOrderId() {
        return orderId;
    }

    /** The order total in {@link #getCurrency()}, a whole number. */
    public long getAmount() {
        return amount;
    }

    /** {@code IRT} (toman) or {@code IRR} (rial). */
    public String getCurrency() {
        return currency;
    }

    /** Where the customer returns: {@code https} on a domain Radif approved for the website. */
    public String getReturnUrl() {
        return returnUrl;
    }

    /** Shown on the payment page; {@code null} for none. */
    public String getDescription() {
        return description;
    }

    String toJson() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("order_id", orderId);
        body.put("amount", amount);
        body.put("currency", currency);
        body.put("return_url", returnUrl);
        if (description != null) {
            body.put("description", description);
        }
        return Json.write(body);
    }

    /** Builds {@link CreatePaymentParams}. Order id, amount, currency and return URL are required. */
    public static final class Builder {

        private String orderId;
        private long amount;
        private String currency;
        private String returnUrl;
        private String description;

        private Builder() {
        }

        /** The shop's order id. */
        public Builder orderId(String orderId) {
            this.orderId = orderId;
            return this;
        }

        /** The order total in the currency; in {@code IRR} a multiple of 10. */
        public Builder amount(long amount) {
            this.amount = amount;
            return this;
        }

        /** {@code IRT} or {@code IRR}. */
        public Builder currency(String currency) {
            this.currency = currency;
            return this;
        }

        /** Where the customer returns after paying or leaving. */
        public Builder returnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
            return this;
        }

        /** Shown on the payment page; at most 100 characters. */
        public Builder description(String description) {
            this.description = description;
            return this;
        }

        /**
         * @throws NullPointerException when the order id, currency or return URL is missing
         */
        public CreatePaymentParams build() {
            return new CreatePaymentParams(this);
        }
    }
}
