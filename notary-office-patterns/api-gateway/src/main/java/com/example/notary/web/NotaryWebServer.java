package com.example.notary.web;

import com.example.notary.http.ApiException;
import com.example.notary.http.ApiServer;
import com.example.notary.http.HttpApiClient;
import com.example.notary.model.Application;
import com.example.notary.model.Models;
import com.example.notary.model.Payment;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class NotaryWebServer extends ApiServer {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final HttpApiClient clientService;
    private final HttpApiClient catalogService;
    private final HttpApiClient applicationService;
    private final HttpApiClient paymentService;
    private final HttpApiClient notificationService;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public NotaryWebServer(int port, HttpApiClient clientService, HttpApiClient catalogService,
                           HttpApiClient applicationService, HttpApiClient paymentService,
                           HttpApiClient notificationService) throws IOException {
        super(port);
        this.clientService = clientService;
        this.catalogService = catalogService;
        this.applicationService = applicationService;
        this.paymentService = paymentService;
        this.notificationService = notificationService;
    }

    @Override
    protected void route(HttpExchange exchange, String method, List<String> parts) throws Exception {
        String path = exchange.getRequestURI().getPath();
        if (!path.startsWith("/api/")) {
            serveStatic(exchange, path);
            return;
        }
        if (parts.equals(List.of("api", "health")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("status", "ok", "service", "api-gateway"));
            return;
        }
        if (parts.equals(List.of("api", "client", "register")) && "POST".equals(method)) {
            sendJson(exchange, 201, clientService.post("/api/client/register", body(exchange)));
            return;
        }
        if (parts.equals(List.of("api", "client", "login")) && "POST".equals(method)) {
            Map<String, Object> client = Models.map(clientService.post("/api/client/login", body(exchange)));
            long clientId = new BigDecimal(client.get("id").toString()).longValue();
            String token = newSession(new Session("CLIENT", clientId));
            sendJson(exchange, 200, Map.of("token", token, "role", "CLIENT", "client", client));
            return;
        }
        if (parts.equals(List.of("api", "notary", "login")) && "POST".equals(method)) {
            Map<String, Object> body = body(exchange);
            String expectedLogin = System.getenv().getOrDefault("NOTARY_LOGIN", "notary");
            String expectedPassword = System.getenv().getOrDefault("NOTARY_PASSWORD", "notary123");
            if (!expectedLogin.equals(text(body, "login")) || !expectedPassword.equals(text(body, "password"))) {
                throw new ApiException(401, "Неверный логин или пароль нотариуса");
            }
            String token = newSession(new Session("NOTARY", 0));
            sendJson(exchange, 200, Map.of("token", token, "role", "NOTARY"));
            return;
        }
        if (parts.size() >= 2 && "services".equals(parts.get(1)) && "GET".equals(method)) {
            if (parts.size() == 2) {
                sendJson(exchange, 200, catalogService.get("/api/services"));
                return;
            }
            if (parts.size() == 3) {
                sendJson(exchange, 200, catalogService.get("/api/services/" + id(parts, 2)));
                return;
            }
        }

        Session session = requireSession(exchange);
        if (parts.equals(List.of("api", "logout")) && "POST".equals(method)) {
            sessions.remove(token(exchange));
            sendJson(exchange, 200, Map.of("success", true));
            return;
        }
        if (parts.size() >= 2 && "client".equals(parts.get(1))) {
            routeClient(exchange, method, parts, session);
            return;
        }
        if (parts.size() >= 2 && "services".equals(parts.get(1))) {
            routeServices(exchange, method, parts, session);
            return;
        }
        if (parts.size() >= 2 && "applications".equals(parts.get(1))) {
            routeApplications(exchange, method, parts, session);
            return;
        }
        if (parts.size() >= 2 && "payment".equals(parts.get(1))) {
            routePayments(exchange, method, parts, session);
            return;
        }
        if (parts.size() == 3 && "notifications".equals(parts.get(1)) && "GET".equals(method)) {
            long clientId = id(parts, 2);
            requireClientAccess(session, clientId);
            sendJson(exchange, 200, notificationService.get("/api/notifications/" + clientId));
            return;
        }
        if (parts.equals(List.of("api", "audit")) && "GET".equals(method)) {
            requireNotary(session);
            sendJson(exchange, 200, applicationService.get("/api/audit"));
            return;
        }
        if (parts.equals(List.of("api", "statistics")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("text", statistics()));
            return;
        }
        throw notFound();
    }

    private void routeClient(HttpExchange exchange, String method, List<String> parts, Session session)
            throws IOException {
        if (parts.size() != 3) {
            throw notFound();
        }
        long clientId = id(parts, 2);
        requireClientAccess(session, clientId);
        if ("GET".equals(method)) {
            sendJson(exchange, 200, clientService.get("/api/client/" + clientId));
            return;
        }
        if ("PUT".equals(method)) {
            sendJson(exchange, 200, clientService.put("/api/client/" + clientId, body(exchange)));
            return;
        }
        throw new ApiException(405, "Метод не поддерживается");
    }

    private void routeServices(HttpExchange exchange, String method, List<String> parts, Session session)
            throws IOException {
        requireNotary(session);
        if (parts.size() == 2 && "POST".equals(method)) {
            sendJson(exchange, 201, catalogService.post("/api/services", body(exchange)));
            return;
        }
        if (parts.size() == 3 && "PUT".equals(method)) {
            sendJson(exchange, 200, catalogService.put("/api/services/" + id(parts, 2), body(exchange)));
            return;
        }
        if (parts.size() == 3 && "DELETE".equals(method)) {
            sendJson(exchange, 200, catalogService.delete("/api/services/" + id(parts, 2)));
            return;
        }
        throw new ApiException(405, "Метод не поддерживается");
    }

    private void routeApplications(HttpExchange exchange, String method, List<String> parts, Session session)
            throws IOException {
        if (parts.size() == 2 && "GET".equals(method)) {
            String path = session.client ? "/api/applications?clientId=" + session.clientId : "/api/applications";
            List<Map<String, Object>> result = applicationService.getList(path).stream()
                    .map(this::applicationView).toList();
            sendJson(exchange, 200, result);
            return;
        }
        if (parts.size() == 2 && "POST".equals(method)) {
            requireClient(session);
            Map<String, Object> body = body(exchange);
            body.put("clientId", session.clientId);
            Map<String, Object> created = Models.map(applicationService.post("/api/applications", body));
            sendJson(exchange, 201, applicationView(created));
            return;
        }
        if (parts.size() < 3) {
            throw notFound();
        }
        long applicationId = id(parts, 2);
        Application application = accessibleApplication(applicationId, session);

        if (parts.size() == 3 && "GET".equals(method)) {
            Map<String, Object> result = applicationView(Models.toMap(application));
            result.put("documents", applicationService.get("/api/applications/" + applicationId + "/documents"));
            result.put("payments", paymentService.get("/api/payment/application/" + applicationId));
            sendJson(exchange, 200, result);
            return;
        }
        if (parts.size() == 3 && "PUT".equals(method)) {
            requireOwner(session, application);
            sendJson(exchange, 200, applicationView(Models.map(applicationService.put(
                    "/api/applications/" + applicationId, body(exchange)))));
            return;
        }
        if (parts.size() == 3 && "DELETE".equals(method)) {
            sendJson(exchange, 200, applicationView(Models.map(applicationService.delete(
                    "/api/applications/" + applicationId))));
            return;
        }
        if (parts.size() == 4 && "status".equals(parts.get(3)) && "PATCH".equals(method)) {
            requireNotary(session);
            sendJson(exchange, 200, applicationView(Models.map(applicationService.patch(
                    "/api/applications/" + applicationId + "/status", body(exchange)))));
            return;
        }
        if (parts.size() == 4 && "receive".equals(parts.get(3)) && "POST".equals(method)) {
            requireOwner(session, application);
            sendJson(exchange, 200, applicationView(Models.map(applicationService.post(
                    "/api/applications/" + applicationId + "/receive", Map.of()))));
            return;
        }
        if (parts.size() >= 4 && "documents".equals(parts.get(3))) {
            routeDocuments(exchange, method, parts, session, application);
            return;
        }
        throw notFound();
    }

    private void routeDocuments(HttpExchange exchange, String method, List<String> parts, Session session,
                                Application application) throws IOException {
        long applicationId = application.getId();
        if (parts.size() == 4 && "POST".equals(method)) {
            requireOwner(session, application);
            sendJson(exchange, 201, applicationService.post(
                    "/api/applications/" + applicationId + "/documents", body(exchange)));
            return;
        }
        if (parts.size() == 5 && "generate".equals(parts.get(4)) && "POST".equals(method)) {
            requireNotary(session);
            sendJson(exchange, 201, applicationService.post(
                    "/api/applications/" + applicationId + "/documents/generate", body(exchange)));
            return;
        }
        if (parts.size() == 6) {
            long documentId = id(parts, 4);
            String path = "/api/applications/" + applicationId + "/documents/" + documentId;
            if ("download".equals(parts.get(5)) && "GET".equals(method)) {
                HttpApiClient.BinaryResponse response = applicationService.getBytes(path + "/download");
                sendBytes(exchange, 200, response.body(), response.contentType(), response.contentDisposition());
                return;
            }
            if ("sign".equals(parts.get(5)) && "POST".equals(method)) {
                requireOwner(session, application);
                sendJson(exchange, 200, applicationService.post(path + "/sign", Map.of()));
                return;
            }
            if ("DELETE".equals(method)) {
                requireOwner(session, application);
                sendJson(exchange, 200, applicationService.delete(path));
                return;
            }
        }
        throw new ApiException(404, "API-маршрут документа не найден");
    }

    private void routePayments(HttpExchange exchange, String method, List<String> parts, Session session)
            throws IOException {
        if (parts.size() == 3 && "POST".equals(method)) {
            long applicationId = id(parts, 2);
            Application application = accessibleApplication(applicationId, session);
            requireOwner(session, application);
            sendJson(exchange, 201, paymentService.post("/api/payment/" + applicationId, body(exchange)));
            return;
        }
        if (parts.size() == 4 && "status".equals(parts.get(3)) && "GET".equals(method)) {
            Payment payment = Models.payment(paymentService.get("/api/payment/" + id(parts, 2) + "/status"));
            accessibleApplication(payment.getApplicationId(), session);
            sendJson(exchange, 200, Models.toMap(payment));
            return;
        }
        throw new ApiException(404, "API-маршрут платежа не найден");
    }

    private Map<String, Object> applicationView(Object value) {
        Map<String, Object> result = new LinkedHashMap<>(Models.map(value));
        Application application = Models.application(value);
        result.put("clientName", Models.client(clientService.get("/api/client/" + application.getClientId()))
                .getFullName());
        result.put("serviceName", Models.service(catalogService.get("/api/services/" + application.getServiceId()))
                .getName());
        return result;
    }

    private String statistics() {
        Map<String, Object> clients = clientService.getObject("/api/statistics");
        Map<String, Object> applications = applicationService.getObject("/api/statistics");
        Map<String, Object> payments = paymentService.getObject("/api/statistics");
        Map<String, Object> notifications = notificationService.getObject("/api/statistics");
        return "клиентов: %s, заявок: %s, платежей: %s, уведомлений: %s, записей аудита: %s".formatted(
                clients.get("clients"), applications.get("applications"), payments.get("payments"),
                notifications.get("notifications"), applications.get("audit"));
    }

    private Application accessibleApplication(long id, Session session) {
        Application application = Models.application(applicationService.get("/api/applications/" + id));
        if (session.client && application.getClientId() != session.clientId) {
            throw new ApiException(403, "Нет доступа к чужой заявке");
        }
        return application;
    }

    private void requireClientAccess(Session session, long clientId) {
        if (session.client && session.clientId != clientId) {
            throw new ApiException(403, "Нет доступа к профилю другого клиента");
        }
    }

    private void requireOwner(Session session, Application application) {
        requireClient(session);
        if (application.getClientId() != session.clientId) {
            throw new ApiException(403, "Операция доступна только владельцу заявки");
        }
    }

    private void requireClient(Session session) {
        if (!session.client) {
            throw new ApiException(403, "Операция доступна только клиенту");
        }
    }

    private void requireNotary(Session session) {
        if (session.client) {
            throw new ApiException(403, "Операция доступна только нотариусу");
        }
    }

    private Session requireSession(HttpExchange exchange) {
        Session session = sessions.get(token(exchange));
        if (session == null) {
            throw new ApiException(401, "Требуется вход в систему");
        }
        return session;
    }

    private String token(HttpExchange exchange) {
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return "";
        }
        return authorization.substring(7);
    }

    private String newSession(Session session) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, session);
        return token;
    }

    private void serveStatic(HttpExchange exchange, String path) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            throw new ApiException(405, "Метод не поддерживается");
        }
        String resourcePath = path.equals("/") ? "/index.html" : path;
        if (resourcePath.contains("..")) {
            throw new ApiException(400, "Некорректный путь");
        }
        try (InputStream resource = NotaryWebServer.class.getResourceAsStream("/web" + resourcePath)) {
            if (resource == null) {
                throw new ApiException(404, "Страница не найдена");
            }
            sendBytes(exchange, 200, resource.readAllBytes(), contentType(resourcePath), null);
        }
    }

    private static final class Session {
        private final String role;
        private final long clientId;
        private final boolean client;

        private Session(String role, long clientId) {
            this.role = role;
            this.clientId = clientId;
            this.client = "CLIENT".equals(role);
        }
    }
}
