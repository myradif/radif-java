package me.radif;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * The Pay with Radif client: create, read and cancel payments from your server.
 *
 * <pre>{@code
 * RadifClient radif = new RadifClient(System.getenv("RADIF_API_KEY"));
 * Payment payment = radif.createPayment(params, RadifClient.newIdempotencyKey());
 * }</pre>
 *
 * <p>The key picks the environment: an {@code rdf_live_} key talks to production, an
 * {@code rdf_test_} key to the sandbox. {@link Builder#sandbox(boolean)} states it instead, and a
 * key that contradicts it is refused; {@link Builder#baseUrl(String)} wins over both. Connection failures,
 * timeouts and the answers 429, 500, 502, 503 and 504 are retried up to {@code maxRetries}
 * times; a create is retried with the same idempotency key. Redirects are never followed, so the
 * key never goes to another host. A client is thread-safe.
 *
 * <p>{@link #verifyMessage} and {@link #matchPayment} need no client: they are static.
 */
public final class RadifClient {

    /** This SDK's version, sent in the {@code User-Agent} header. */
    public static final String VERSION = "1.1.0";

    /** Production's base URL, used for {@code rdf_live_} keys and {@code sandbox(false)}. */
    public static final String PRODUCTION_BASE_URL = "https://api.myradif.com/api/v1";

    /** The sandbox's base URL, used for {@code rdf_test_} keys and {@code sandbox(true)}. */
    public static final String SANDBOX_BASE_URL = "https://api-stage.radif.me/api/v1";

    /** The timeout of each attempt when none is given. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    /** How many times a failed call is retried when no other number is given. */
    public static final int DEFAULT_MAX_RETRIES = 2;

    private static final Pattern API_KEY_SHAPE = Pattern.compile("rdf_(test|live)_[A-Za-z0-9_-]+");
    private static final String LIVE_KEY_PREFIX = "rdf_live_";
    private static final String TEST_KEY_PREFIX = "rdf_test_";
    private static final String PAYMENT_ID_INVALID_CODE = "payment_id_invalid";
    private static final String IDEMPOTENCY_KEY_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int IDEMPOTENCY_KEY_LENGTH = 32;
    private static final Pattern IDEMPOTENCY_KEY_SHAPE = Pattern.compile("[A-Za-z0-9_-]{8,64}");
    private static final String IDEMPOTENCY_KEY_INVALID_CODE = "idempotency_key_invalid";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String apiKey;
    private final String baseUrl;
    private final Duration timeout;
    private final int maxRetries;
    private final HttpClient httpClient;
    private final RetryPolicy.Sleeper sleeper;
    private final String userAgent;

    /**
     * A client with the default options: production for an {@code rdf_live_} key, the sandbox
     * for an {@code rdf_test_} key, a 30 s timeout and two retries.
     *
     * @throws RadifException with the code {@code configuration} when the key is not {@code rdf_test_}
     *                        or {@code rdf_live_} followed by {@code A-Z a-z 0-9 _ -}
     */
    public RadifClient(String apiKey) {
        this(builder(apiKey));
    }

    private RadifClient(Builder builder) {
        this.apiKey = builder.apiKey;
        this.baseUrl = resolveBaseUrl(builder.apiKey, builder.baseUrl, builder.sandbox);
        this.timeout = builder.timeout;
        this.maxRetries = builder.maxRetries;
        this.httpClient = builder.httpClient != null
                ? builder.httpClient
                : HttpClient.newBuilder()
                        .connectTimeout(builder.timeout)
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
        this.sleeper = builder.sleeper;
        this.userAgent = "radif-java/" + VERSION + " (Java " + System.getProperty("java.version") + ")";
    }

    /**
     * Starts building a client for this API key.
     *
     * @param apiKey the website's key, {@code rdf_test_…} or {@code rdf_live_…}
     */
    public static Builder builder(String apiKey) {
        return new Builder(apiKey);
    }

    /**
     * Creates the payment of one order and answers where to send the customer
     * ({@link Payment#getCheckoutUrl()}).
     *
     * <p>Make one idempotency key per payment attempt with {@link #newIdempotencyKey()}, store it
     * with the order, and send the same key again when you retry after an unknown outcome.
     *
     * @param params         the order's payment
     * @param idempotencyKey 8–64 characters of {@code A-Z a-z 0-9 _ -}
     * @throws ValidationException with the code {@code idempotency_key_invalid}, before any request, for
     *                             a key of another shape
     * @throws RadifException     a subclass for the family of the failure
     * @throws ConnectionException when no answer came; the outcome is unknown, so send the same
     *                             key again
     */
    public Payment createPayment(CreatePaymentParams params, String idempotencyKey) {
        Objects.requireNonNull(params, "params");
        requireValidIdempotencyKey(idempotencyKey);
        HttpRequest request = requestTo("/shop/payments")
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", idempotencyKey)
                .POST(HttpRequest.BodyPublishers.ofString(params.toJson(), StandardCharsets.UTF_8))
                .build();
        return send(request, true);
    }

    /**
     * Reads a payment. Read it before you mark an order paid, whatever the browser or a message
     * said, and judge it with {@link #matchPayment}.
     *
     * @param paymentId the payment's id, as {@link #createPayment} answered it
     * @throws NotFoundException   when no payment with this id belongs to the website
     * @throws ValidationException with the code {@code payment_id_invalid}, before any request, for an
     *                             empty id, {@code .} or {@code ..}
     */
    public Payment getPayment(String paymentId) {
        HttpRequest request = requestTo(paymentPath(paymentId)).GET().build();
        return send(request, false);
    }

    /**
     * Cancels a pending payment so its page stops taking money. A canceled payment answers as it
     * is.
     *
     * @param paymentId the payment's id
     * @throws ValidationException with the code {@code payment_id_invalid}, before any request, for an
     *                             empty id, {@code .} or {@code ..}
     * @throws ConflictException with {@code shop_payment_processing} or {@code shop_payment_final}
     */
    public Payment cancelPayment(String paymentId) {
        HttpRequest request = requestTo(paymentPath(paymentId) + "/cancel")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return send(request, false);
    }

    /** Makes a new idempotency key: 32 random characters of {@code A-Z a-z 0-9}. */
    public static String newIdempotencyKey() {
        char[] key = new char[IDEMPOTENCY_KEY_LENGTH];
        for (int i = 0; i < key.length; i++) {
            key[i] = IDEMPOTENCY_KEY_ALPHABET.charAt(RANDOM.nextInt(IDEMPOTENCY_KEY_ALPHABET.length()));
        }
        return new String(key);
    }

    /**
     * Verifies a message's {@code Radif-Signature} over its raw body, with five minutes of
     * tolerance against the system clock, and answers the event.
     *
     * @param rawBody         the request body exactly as received, never a re-serialised one
     * @param signatureHeader the {@code Radif-Signature} header
     * @param secret          the website's message secret, {@code rdf_sig_…}
     * @throws SignatureVerificationException when the message must not be acted on
     */
    public static PaymentEvent verifyMessage(byte[] rawBody, String signatureHeader, String secret) {
        return verifyMessage(rawBody, signatureHeader, secret, VerifyOptions.defaults());
    }

    /**
     * Verifies a message's {@code Radif-Signature} over its raw body and answers the event.
     *
     * @param rawBody         the request body exactly as received, never a re-serialised one
     * @param signatureHeader the {@code Radif-Signature} header
     * @param secret          the website's message secret, {@code rdf_sig_…}
     * @param options         the tolerance and the clock
     * @throws SignatureVerificationException when the message must not be acted on
     */
    public static PaymentEvent verifyMessage(byte[] rawBody, String signatureHeader, String secret,
            VerifyOptions options) {
        return MessageSignature.verify(rawBody, signatureHeader, secret, Objects.requireNonNull(options, "options"));
    }

    /**
     * Judges a payment read from Radif against what the order expects. Only
     * {@link PaymentVerdict#PAID} may mark the order paid.
     */
    public static PaymentMatch matchPayment(Payment payment, ExpectedPayment expected) {
        return PaymentMatcher.match(Objects.requireNonNull(payment, "payment"),
                Objects.requireNonNull(expected, "expected"));
    }

    String baseUrl() {
        return baseUrl;
    }

    private static void requireValidIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || !IDEMPOTENCY_KEY_SHAPE.matcher(idempotencyKey).matches()) {
            throw new ValidationException(0, IDEMPOTENCY_KEY_INVALID_CODE,
                    "The idempotency key must be 8-64 characters of A-Z a-z 0-9 _ -; make one with newIdempotencyKey().",
                    null);
        }
    }

    private static RadifException configurationError(String message) {
        return new RadifException(0, RadifException.CONFIGURATION_CODE, message, null);
    }

    private static String paymentPath(String paymentId) {
        if (paymentId == null || paymentId.isEmpty() || paymentId.equals(".") || paymentId.equals("..")) {
            throw new ValidationException(0, PAYMENT_ID_INVALID_CODE,
                    "The payment id must not be empty, \".\" or \"..\".", null);
        }
        return "/shop/payments/" + PathSegment.escape(paymentId);
    }

    private HttpRequest.Builder requestTo(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(timeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Accept", "application/json")
                .header("Accept-Language", "en")
                .header("User-Agent", userAgent);
    }

    private Payment send(HttpRequest request, boolean isCreate) {
        int retriesDone = 0;
        while (true) {
            HttpResponse<byte[]> response;
            try {
                response = sendWithinTimeout(request);
            } catch (IOException | TimeoutException noAnswer) {
                if (retriesDone < maxRetries) {
                    waitBeforeRetry(++retriesDone, isCreate);
                    continue;
                }
                throw connectionFailure(isCreate, noAnswer);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw connectionFailure(isCreate, interrupted);
            }
            int status = response.statusCode();
            String body = new String(response.body(), StandardCharsets.UTF_8);
            if (status >= 200 && status <= 299) {
                return parsePayment(status, body);
            }
            if (ApiErrors.isRetryable(status) && retriesDone < maxRetries) {
                waitBeforeRetry(++retriesDone, isCreate);
                continue;
            }
            throw ApiErrors.fromAnswer(status, body);
        }
    }

    /**
     * Sends one attempt and reads its whole body within the timeout. {@link HttpRequest#timeout}
     * alone stops at the response headers, so a body that stalls would otherwise wait forever.
     */
    private HttpResponse<byte[]> sendWithinTimeout(HttpRequest request)
            throws IOException, TimeoutException, InterruptedException {
        CompletableFuture<HttpResponse<byte[]>> attempt =
                httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        try {
            return attempt.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException | InterruptedException abandoned) {
            attempt.cancel(true);
            throw abandoned;
        } catch (ExecutionException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof IOException) {
                throw (IOException) cause;
            }
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new IOException(cause);
        }
    }

    private void waitBeforeRetry(int retryNumber, boolean isCreate) {
        try {
            sleeper.sleep(RetryPolicy.delayBeforeRetry(retryNumber));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw connectionFailure(isCreate, interrupted);
        }
    }

    private static Payment parsePayment(int status, String body) {
        try {
            return Payment.fromJson(body);
        } catch (JsonException notAPayment) {
            throw new RadifException(0, RadifException.INVALID_RESPONSE_CODE,
                    "Radif answered HTTP " + status + " with a body that is not a payment: " + notAPayment.getMessage(),
                    null);
        }
    }

    private static ConnectionException connectionFailure(boolean isCreate, Exception cause) {
        String message = "No answer from Radif: " + cause.getClass().getSimpleName() + ".";
        if (isCreate) {
            message += " The outcome of the payment is unknown: call createPayment again with the same idempotency key.";
        }
        return new ConnectionException(message, cause);
    }

    private static String resolveBaseUrl(String apiKey, String configuredBaseUrl, Boolean sandbox) {
        if (Boolean.TRUE.equals(sandbox) && apiKey.startsWith(LIVE_KEY_PREFIX)) {
            throw configurationError("An rdf_live_ key works only in production: drop sandbox(true), "
                    + "or use an rdf_test_ key for the sandbox.");
        }
        if (Boolean.FALSE.equals(sandbox) && apiKey.startsWith(TEST_KEY_PREFIX)) {
            throw configurationError("An rdf_test_ key works only in the sandbox: pass sandbox(true), "
                    + "or use an rdf_live_ key for production.");
        }
        if (configuredBaseUrl != null && !configuredBaseUrl.isEmpty()) {
            return configuredBaseUrl.endsWith("/")
                    ? configuredBaseUrl.substring(0, configuredBaseUrl.length() - 1)
                    : configuredBaseUrl;
        }
        boolean useSandbox = sandbox != null ? sandbox : apiKey.startsWith(TEST_KEY_PREFIX);
        return useSandbox ? SANDBOX_BASE_URL : PRODUCTION_BASE_URL;
    }

    /** Builds a {@link RadifClient}. Only the API key is required. */
    public static final class Builder {

        private final String apiKey;
        private String baseUrl;
        private Boolean sandbox;
        private Duration timeout = DEFAULT_TIMEOUT;
        private int maxRetries = DEFAULT_MAX_RETRIES;
        private HttpClient httpClient;
        private RetryPolicy.Sleeper sleeper = RetryPolicy.THREAD_SLEEPER;

        private Builder(String apiKey) {
            if (apiKey == null || !API_KEY_SHAPE.matcher(apiKey).matches()) {
                throw configurationError("The API key must be rdf_test_ or rdf_live_ followed only by A-Z a-z 0-9 _ -; "
                        + "check for a trailing newline or space.");
            }
            this.apiKey = apiKey;
        }

        /** The API's base URL. When set it wins over {@link #sandbox(boolean)} and the key. */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /**
         * {@code true} for the sandbox, {@code false} for production. When not set, the key decides:
         * {@code rdf_live_} is production, {@code rdf_test_} the sandbox.
         */
        public Builder sandbox(boolean sandbox) {
            this.sandbox = sandbox;
            return this;
        }

        /**
         * The timeout of each attempt, the answer's whole body included; 30 s when not set.
         *
         * @throws RadifException with the code {@code configuration} for a timeout of zero or less
         */
        public Builder timeout(Duration timeout) {
            if (timeout == null || timeout.isZero() || timeout.isNegative()) {
                throw configurationError("The timeout must be positive.");
            }
            this.timeout = timeout;
            return this;
        }

        /** How many times a failed call is retried; 2 when not set, 0 for none. */
        public Builder maxRetries(int maxRetries) {
            if (maxRetries < 0) {
                throw new IllegalArgumentException("maxRetries must not be negative");
            }
            this.maxRetries = maxRetries;
            return this;
        }

        /**
         * The HTTP client to send with, such as one with your proxy settings. It must not follow
         * redirects ({@link HttpClient.Redirect#NEVER}, the JDK's default), or a redirect could carry
         * the key to another host.
         */
        public Builder httpClient(HttpClient httpClient) {
            this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
            return this;
        }

        Builder sleeper(RetryPolicy.Sleeper sleeper) {
            this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
            return this;
        }

        /**
         * @throws RadifException with the code {@code configuration} when the key contradicts {@link #sandbox(boolean)}
         */
        public RadifClient build() {
            return new RadifClient(this);
        }
    }
}
