package me.radif;

/**
 * A message did not verify, so it must not be acted on.
 *
 * <p>{@link #getReason()} says why. The status is always 0: no API call was made.
 */
public class SignatureVerificationException extends RadifException {

    private static final long serialVersionUID = 1L;

    /** Why a message was refused. */
    public enum Reason {
        /** The message secret is empty, so nothing could be verified. */
        SECRET_MISSING("signature_secret_missing"),
        /** The {@code Radif-Signature} header has no {@code t}, a non-integer {@code t}, or no {@code v1}. */
        MALFORMED("signature_malformed"),
        /** The header's time is further from the clock than the tolerance allows. */
        STALE("signature_stale"),
        /** No {@code v1} matches the body (it was changed, re-serialised or signed with another secret), or the signed body is not a payment event. */
        MISMATCH("signature_mismatch");

        private final String code;

        Reason(String code) {
            this.code = code;
        }

        /** The error code this reason is reported with. */
        public String code() {
            return code;
        }
    }

    private final Reason reason;

    /**
     * @param reason  why the message was refused
     * @param message the error for people
     */
    public SignatureVerificationException(Reason reason, String message) {
        super(0, reason.code(), message, null);
        this.reason = reason;
    }

    /** Why the message was refused. */
    public Reason getReason() {
        return reason;
    }
}
