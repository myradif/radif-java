package me.radif;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A local HTTP server under {@code /api/v1} that answers each request with the next scripted
 * answer (repeating the last one) and records what it received.
 */
final class ScriptedServer implements AutoCloseable {

    static final String API_KEY = "rdf_test_" + "x".repeat(43);

    static final class Answer {
        final int status;
        final String body;

        Answer(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }

    static final class ReceivedRequest {
        final String method;
        final String rawPath;
        final Map<String, List<String>> headers;
        final String body;

        ReceivedRequest(String method, String rawPath, Map<String, List<String>> headers, String body) {
            this.method = method;
            this.rawPath = rawPath;
            this.headers = headers;
            this.body = body;
        }

        String header(String name) {
            for (Map.Entry<String, List<String>> header : headers.entrySet()) {
                if (header.getKey().equalsIgnoreCase(name)) {
                    return header.getValue().get(0);
                }
            }
            return null;
        }
    }

    private final HttpServer server;
    private final Deque<Answer> answers = new ArrayDeque<>();
    private final List<ReceivedRequest> received = new CopyOnWriteArrayList<>();
    private volatile String redirectLocation;

    ScriptedServer(Answer... script) throws IOException {
        for (Answer answer : script) {
            answers.add(answer);
        }
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::answer);
        server.start();
    }

    static Answer answer(int status, String body) {
        return new Answer(status, body);
    }

    /** Adds a {@code Location} header with this address to every answer. */
    void redirectTo(String location) {
        this.redirectLocation = location;
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1";
    }

    List<ReceivedRequest> received() {
        return received;
    }

    RadifClient.Builder clientBuilder() {
        return RadifClient.builder(API_KEY).baseUrl(baseUrl()).sleeper(duration -> { });
    }

    private void answer(HttpExchange exchange) throws IOException {
        String body;
        try (InputStream requestBody = exchange.getRequestBody()) {
            body = new String(requestBody.readAllBytes(), StandardCharsets.UTF_8);
        }
        received.add(new ReceivedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                exchange.getRequestHeaders(), body));
        Answer answer;
        synchronized (answers) {
            answer = answers.size() > 1 ? answers.poll() : answers.peek();
        }
        byte[] bytes = answer.body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        if (redirectLocation != null) {
            exchange.getResponseHeaders().add("Location", redirectLocation);
        }
        exchange.sendResponseHeaders(answer.status, bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream responseBody = exchange.getResponseBody()) {
            responseBody.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
