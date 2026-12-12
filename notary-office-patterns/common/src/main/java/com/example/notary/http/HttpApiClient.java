package com.example.notary.http;

import com.example.notary.web.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

public class HttpApiClient {

    private final String baseUrl;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public HttpApiClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    public Object get(String path) {
        return request("GET", path, null);
    }

    public Object post(String path, Object body) {
        return request("POST", path, body);
    }

    public Object put(String path, Object body) {
        return request("PUT", path, body);
    }

    public Object patch(String path, Object body) {
        return request("PATCH", path, body);
    }

    public Object delete(String path) {
        return request("DELETE", path, null);
    }

    public Object request(String method, String path, Object body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(15));
            if (body == null) {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                builder.header("Content-Type", "application/json; charset=UTF-8")
                        .method(method, HttpRequest.BodyPublishers.ofString(
                                Json.stringify(body), StandardCharsets.UTF_8));
            }
            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 400) {
                throw remoteError(response.statusCode(), response.body());
            }
            return response.body().isBlank() ? null : Json.parse(response.body());
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ApiException(503, "Сервис недоступен: " + baseUrl, e);
        }
    }

    public BinaryResponse getBytes(String path) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() >= 400) {
                throw remoteError(response.statusCode(), new String(response.body(), StandardCharsets.UTF_8));
            }
            return new BinaryResponse(response.body(),
                    response.headers().firstValue("Content-Type").orElse("application/octet-stream"),
                    response.headers().firstValue("Content-Disposition").orElse(null));
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ApiException(503, "Сервис недоступен: " + baseUrl, e);
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getObject(String path) {
        return (Map<String, Object>) get(path);
    }

    @SuppressWarnings("unchecked")
    public List<Object> getList(String path) {
        return (List<Object>) get(path);
    }

    private ApiException remoteError(int status, String body) {
        String message = "Удалённый сервис вернул ошибку " + status;
        try {
            Object error = Json.parseObject(body).get("error");
            if (error != null) {
                message = error.toString();
            }
        } catch (RuntimeException ignored) {
        }
        return new ApiException(status, message);
    }

    public record BinaryResponse(byte[] body, String contentType, String contentDisposition) {
    }
}
