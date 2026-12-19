package me.radif;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A raw socket HTTP server for failures a real server cannot be asked for: its first
 * {@code faultyConnections} connections suffer the given {@link Fault}, and later ones are
 * answered {@code 201} with the given body. Each connection runs on its own thread.
 */
final class RawHttpServer implements AutoCloseable {

    /** What goes wrong on a faulty connection. */
    enum Fault {
        /** The connection is reset before any answer. */
        DROP,
        /** The headers promise 100 bytes, ten arrive, then the connection closes. */
        CUT_BODY,
        /** The headers promise 100 bytes, one arrives, then nothing until the server closes. */
        STALL_BODY
    }

    private final ServerSocket socket;
    private final int faultyConnections;
    private final Fault fault;
    private final String answerBody;
    private final AtomicInteger connections = new AtomicInteger();
    private final List<String> idempotencyKeys = new CopyOnWriteArrayList<>();
    private final List<String> authorizations = new CopyOnWriteArrayList<>();
    private final List<Socket> openConnections = new CopyOnWriteArrayList<>();

    RawHttpServer(int faultyConnections, Fault fault, String answerBody) throws IOException {
        this.faultyConnections = faultyConnections;
        this.fault = fault;
        this.answerBody = answerBody;
        this.socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread acceptor = new Thread(this::acceptConnections);
        acceptor.setDaemon(true);
        acceptor.start();
    }

    String baseUrl() {
        return "http://127.0.0.1:" + socket.getLocalPort() + "/api/v1";
    }

    int connections() {
        return connections.get();
    }

    List<String> idempotencyKeys() {
        return idempotencyKeys;
    }

    List<String> authorizations() {
        return authorizations;
    }

    private void acceptConnections() {
        while (!socket.isClosed()) {
            try {
                Socket connection = socket.accept();
                openConnections.add(connection);
                int connectionNumber = connections.incrementAndGet();
                Thread handler = new Thread(() -> handle(connection, connectionNumber));
                handler.setDaemon(true);
                handler.start();
            } catch (IOException closed) {
                return;
            }
        }
    }

    private void handle(Socket connection, int connectionNumber) {
        try (connection) {
            if (connectionNumber <= faultyConnections && fault == Fault.DROP) {
                connection.setSoLinger(true, 0);
                return;
            }
            readRequest(connection);
            OutputStream out = connection.getOutputStream();
            if (connectionNumber > faultyConnections) {
                byte[] body = answerBody.getBytes(StandardCharsets.UTF_8);
                out.write(head(201, body.length));
                out.write(body);
                out.flush();
                return;
            }
            out.write(head(200, 100));
            out.write(fault == Fault.CUT_BODY ? "{\"id\":\"6f0b".getBytes(StandardCharsets.US_ASCII) : new byte[] {'{'});
            out.flush();
            if (fault == Fault.STALL_BODY) {
                Thread.sleep(30_000);
            }
        } catch (IOException | InterruptedException closed) {
            Thread.currentThread().interrupt();
        }
    }

    private void readRequest(Socket connection) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
        int contentLength = 0;
        String line;
        while ((line = reader.readLine()) != null && !line.isEmpty()) {
            String lower = line.toLowerCase();
            String value = line.substring(line.indexOf(':') + 1).trim();
            if (lower.startsWith("idempotency-key:")) {
                idempotencyKeys.add(value);
            } else if (lower.startsWith("authorization:")) {
                authorizations.add(value);
            } else if (lower.startsWith("content-length:")) {
                contentLength = Integer.parseInt(value);
            }
        }
        for (int i = 0; i < contentLength; i++) {
            reader.read();
        }
    }

    private static byte[] head(int status, int contentLength) {
        return ("HTTP/1.1 " + status + " OK\r\nContent-Type: application/json\r\nContent-Length: " + contentLength
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
    }

    @Override
    public void close() throws IOException {
        socket.close();
        for (Socket connection : openConnections) {
            connection.close();
        }
    }
}
