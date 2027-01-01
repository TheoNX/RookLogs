package io.github.theonx.rooklogs.discord;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.theonx.rooklogs.config.WebhookAddress;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Answers like Discord: a limit of posts, a limit of size, deleted messages and refused webhooks. */
final class FakeDiscord implements AutoCloseable {

    private static final int POSTS_AT_ONCE = 5;
    private static final long RESET_MILLIS = 400;

    record Received(String method, String message, String body, int status) {

        boolean hasFile() {
            return body.contains("name=\"files[0]\"");
        }

        JsonObject json() {
            String json = hasFile() ? body.substring(body.indexOf('{'), body.indexOf("\r\n--", body.indexOf('{'))) : body;
            return JsonParser.parseString(json).getAsJsonObject();
        }
    }

    final List<Received> received = new CopyOnWriteArrayList<>();
    final Map<String, String> messages = new ConcurrentHashMap<>();
    volatile long largestFile = 100L * 1024 * 1024;
    volatile int refuseWith;
    volatile long refused;
    volatile int uploadMillis;

    private final HttpServer server;
    private final AtomicInteger ids = new AtomicInteger();
    private int used;
    private long resetsAt;

    FakeDiscord() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::answer);
        server.start();
    }

    WebhookAddress webhook(long id) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/webhooks/" + id + "/secret-token";
        return new WebhookAddress(url, id, "");
    }

    List<Received> accepted() {
        return received.stream().filter(request -> request.status() / 100 == 2).toList();
    }

    private void answer(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        String path = exchange.getRequestURI().getPath();
        String message = path.contains("/messages/") ? path.substring(path.lastIndexOf('/') + 1) : "";
        Received request = new Received(
                exchange.getRequestMethod(), message, new String(body, StandardCharsets.UTF_8), 0);
        if (request.hasFile() && uploadMillis > 0) {
            pause();
        }
        int status = status(exchange, request, body.length);
        received.add(new Received(request.method(), message, request.body(), status));
        respond(exchange, status, answerBody(request, status, exchange.getRequestURI().getPath()));
    }

    private synchronized int status(HttpExchange exchange, Received request, int size) {
        if (refuseWith != 0 || refused == Long.parseLong(exchange.getRequestURI().getPath().split("/")[2])) {
            return refuseWith != 0 ? refuseWith : 404;
        }
        long now = System.currentTimeMillis();
        if (now >= resetsAt) {
            used = 0;
            resetsAt = now + RESET_MILLIS;
        }
        used++;
        String left = String.valueOf((resetsAt - now) / 1_000.0);
        exchange.getResponseHeaders().add("X-RateLimit-Bucket", "same");
        exchange.getResponseHeaders().add("X-RateLimit-Remaining", String.valueOf(Math.max(0, POSTS_AT_ONCE - used)));
        exchange.getResponseHeaders().add("X-RateLimit-Reset-After", left);
        if (used > POSTS_AT_ONCE) {
            exchange.getResponseHeaders().add("Retry-After", left);
            return 429;
        }
        if (!request.method().equals("DELETE") && hasRoleTwice(request)) {
            return 400;
        }
        if (request.hasFile() && size > largestFile) {
            return 413;
        }
        return request.message().isEmpty() || messages.containsKey(request.message()) ? 200 : 404;
    }

    private static boolean hasRoleTwice(Received request) {
        List<JsonElement> roles =
                request.json().getAsJsonObject("allowed_mentions").getAsJsonArray("roles").asList();
        return roles.size() != Set.copyOf(roles).size();
    }

    private String answerBody(Received request, int status, String path) {
        if (status == 404 && refuseWith == 0 && !path.contains("/" + refused + "/")) {
            return "{\"message\": \"Unknown Message\", \"code\": 10008}";
        }
        if (status != 200) {
            return "{\"message\": \"No\", \"code\": 0}";
        }
        String id = request.message().isEmpty() ? String.valueOf(ids.incrementAndGet()) : request.message();
        messages.put(id, request.body());
        return "{\"id\": \"" + id + "\"}";
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (exchange) {
            exchange.getResponseBody().write(bytes);
        }
    }

    private void pause() {
        try {
            Thread.sleep(uploadMillis);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
