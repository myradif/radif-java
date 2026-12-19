package me.radif;

/**
 * No answer came from Radif: the connection failed or timed out after every retry.
 *
 * <p>After {@code createPayment} the outcome is unknown. Send the same request again with the
 * same idempotency key; Radif answers the payment it made, if it made one.
 */
public class ConnectionException extends RadifException {

    private static final long serialVersionUID = 1L;

    /** The code of every connection error. */
    public static final String CODE = "connection_failed";

    /**
     * @param message what failed
     * @param cause   the underlying I/O failure
     */
    public ConnectionException(String message, Throwable cause) {
        super(0, CODE, message, null, cause);
    }
}
