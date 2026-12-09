package com.frankstiwrx.gitradar.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/** Servidor HTTP local que simula a API do GitHub nos testes (sem acesso à internet). */
public final class FakeGitHub implements AutoCloseable {

    public record Req(String path, String query, Map<String, List<String>> headers) {
        public String header(String name) {
            for (var e : headers.entrySet()) {
                if (e.getKey().equalsIgnoreCase(name) && !e.getValue().isEmpty()) {
                    return e.getValue().get(0);
                }
            }
            return null;
        }
    }

    public record Res(int status, String body, Map<String, String> headers) {
        public static Res ok(String body) {
            return new Res(200, body, Map.of());
        }

        public static Res status(int status, String body) {
            return new Res(status, body, Map.of());
        }

        public Res with(String name, String value) {
            var m = new java.util.HashMap<>(headers);
            m.put(name, value);
            return new Res(status, body, m);
        }
    }

    private final HttpServer server;
    public final List<Req> requests = new CopyOnWriteArrayList<>();
    private volatile Function<Req, Res> handler = r -> Res.status(404, "{\"message\":\"Not Found\"}");
    private volatile long delayMillis;

    public FakeGitHub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public FakeGitHub handler(Function<Req, Res> h) {
        this.handler = h;
        return this;
    }

    public FakeGitHub delay(long millis) {
        this.delayMillis = millis;
        return this;
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public URI base() {
        return URI.create("http://127.0.0.1:" + port());
    }

    private void handle(HttpExchange ex) throws IOException {
        Req req = new Req(ex.getRequestURI().getPath(), ex.getRequestURI().getRawQuery(), ex.getRequestHeaders());
        requests.add(req);
        try {
            if (delayMillis > 0) {
                Thread.sleep(delayMillis);
            }
            Res res = handler.apply(req);
            byte[] body = res.body().getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            res.headers().forEach((k, v) -> ex.getResponseHeaders().add(k, v));
            ex.sendResponseHeaders(res.status(), res.status() == 304 ? -1 : body.length);
            if (res.status() != 304) {
                ex.getResponseBody().write(body);
            }
        } catch (InterruptedException | IOException ignored) {
            // cliente cancelou/fechou a conexão
        } finally {
            ex.close();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
