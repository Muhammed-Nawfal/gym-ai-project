package com.gymai.backend;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

/**
 * A stand-in for Supabase Storage for tests: records every request it receives and answers with a
 * configurable status. Lets us check exactly what the backend would send to the real thing
 * without needing network access or real credentials.
 */
class FakeSupabaseServer implements AutoCloseable {

    record Recorded(String method, String path, Headers headers, byte[] body) {
        String bodyText() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    final List<Recorded> requests = new CopyOnWriteArrayList<>();
    volatile int status = 200;
    volatile String responseBody = "{\"Key\":\"ok\"}";

    private final HttpServer server;

    FakeSupabaseServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            requests.add(new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                exchange.getRequestHeaders(), body));
            byte[] reply = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });
        server.start();
    }

    /** Base address, like https://abc.supabase.co (no trailing slash). */
    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void reset() {
        requests.clear();
        status = 200;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
