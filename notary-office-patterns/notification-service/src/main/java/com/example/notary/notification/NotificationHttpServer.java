package com.example.notary.notification;

import com.example.notary.http.ApiServer;
import com.example.notary.model.Application;
import com.example.notary.model.Client;
import com.example.notary.model.Models;
import com.example.notary.model.Notification;
import com.example.notary.model.NotificationType;
import com.example.notary.service.NotificationService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public final class NotificationHttpServer extends ApiServer {

    private final NotificationService notificationService;

    public NotificationHttpServer(int port, NotificationService notificationService) throws IOException {
        super(port);
        this.notificationService = notificationService;
    }

    @Override
    protected void route(HttpExchange exchange, String method, List<String> parts) throws Exception {
        if (parts.equals(List.of("api", "health")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("status", "ok", "service", "notification-service"));
            return;
        }
        if (parts.equals(List.of("api", "events", "applications")) && "POST".equals(method)) {
            Map<String, Object> event = body(exchange);
            NotificationType type = NotificationType.valueOf(text(event, "type"));
            Application application = Models.application(event.get("application"));
            Client client = Models.client(event.get("client"));
            Notification notification = notificationService.handleEvent(type, application, client);
            sendJson(exchange, 202, Models.toMap(notification));
            return;
        }
        if (parts.size() == 3 && "api".equals(parts.get(0)) && "notifications".equals(parts.get(1))
                && "GET".equals(method)) {
            sendJson(exchange, 200, notificationService.findByClientId(id(parts, 2)).stream()
                    .map(Models::toMap).toList());
            return;
        }
        if (parts.equals(List.of("api", "statistics")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("notifications", notificationService.findAll().size()));
            return;
        }
        throw notFound();
    }
}
