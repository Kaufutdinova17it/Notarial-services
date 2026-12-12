package com.example.notary.http;

import com.example.notary.web.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

public abstract class ApiServer {

    private static final int MAX_BODY_SIZE = 12 * 1024 * 1024;

    private final HttpServer server;

    protected ApiServer(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newFixedThreadPool(8));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    protected abstract void route(HttpExchange exchange, String method, List<String> parts) throws Exception;

    private void handle(HttpExchange exchange) throws IOException {
        try {
            if ("OPTIONS".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }
            route(exchange, exchange.getRequestMethod(), parts(exchange.getRequestURI().getPath()));
        } catch (ApiException e) {
            sendJson(exchange, e.getStatus(), Map.of("error", message(e)));
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", message(e)));
        } catch (IllegalStateException e) {
            sendJson(exchange, 409, Map.of("error", message(e)));
        } catch (Exception e) {
            e.printStackTrace();
            sendJson(exchange, 500, Map.of("error", "Внутренняя ошибка сервера"));
        } finally {
            exchange.close();
        }
    }

    protected Map<String, Object> body(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_BODY_SIZE + 1);
        if (bytes.length > MAX_BODY_SIZE) {
            throw new ApiException(413, "Слишком большой запрос");
        }
        return Json.parseObject(new String(bytes, StandardCharsets.UTF_8));
    }

    protected String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? "" : value.toString();
    }

    protected BigDecimal decimal(Map<String, Object> body, String key) {
        String value = text(body, key);
        return value.isBlank() ? null : new BigDecimal(value);
    }

    protected BigDecimal number(Map<String, Object> body, String key) {
        BigDecimal value = decimal(body, key);
        if (value == null) {
            throw new IllegalArgumentException("Не указано поле " + key);
        }
        return value;
    }

    protected long id(List<String> parts, int index) {
        try {
            return Long.parseLong(parts.get(index));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Некорректный числовой идентификатор");
        }
    }

    protected List<String> parts(String path) {
        List<String> result = new ArrayList<>();
        for (String part : path.split("/")) {
            if (!part.isBlank()) {
                result.add(URLDecoder.decode(part, StandardCharsets.UTF_8));
            }
        }
        return result;
    }

    protected void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        sendBytes(exchange, status, Json.stringify(value).getBytes(StandardCharsets.UTF_8),
                "application/json; charset=UTF-8", null);
    }

    protected void sendBytes(HttpExchange exchange, int status, byte[] bytes, String contentType,
                             String contentDisposition) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        if (contentDisposition != null) {
            exchange.getResponseHeaders().set("Content-Disposition", contentDisposition);
        }
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    protected String contentType(String path) {
        if (path.endsWith(".html")) return "text/html; charset=UTF-8";
        if (path.endsWith(".css")) return "text/css; charset=UTF-8";
        if (path.endsWith(".js")) return "application/javascript; charset=UTF-8";
        if (path.endsWith(".svg")) return "image/svg+xml";
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".pdf")) return "application/pdf";
        if (path.endsWith(".json")) return "application/json; charset=UTF-8";
        return "application/octet-stream";
    }

    protected ApiException notFound() {
        return new ApiException(404, "API-маршрут не найден");
    }

    protected String message(Exception e) {
        return e.getMessage() == null ? "Операция не выполнена" : e.getMessage();
    }
}
