package com.example.notary.client;

import com.example.notary.http.ApiServer;
import com.example.notary.model.Client;
import com.example.notary.model.Models;
import com.example.notary.service.ClientService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public final class ClientHttpServer extends ApiServer {

    private final ClientService clientService;

    public ClientHttpServer(int port, ClientService clientService) throws IOException {
        super(port);
        this.clientService = clientService;
    }

    @Override
    protected void route(HttpExchange exchange, String method, List<String> parts) throws Exception {
        if (parts.equals(List.of("api", "health")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("status", "ok", "service", "client-service"));
            return;
        }
        if (parts.equals(List.of("api", "client", "register")) && "POST".equals(method)) {
            Map<String, Object> body = body(exchange);
            Client client = clientService.registerClient(text(body, "fullName"), text(body, "passportData"),
                    text(body, "phone"), text(body, "email"), text(body, "password"));
            sendJson(exchange, 201, Models.toMap(client));
            return;
        }
        if (parts.equals(List.of("api", "client", "login")) && "POST".equals(method)) {
            Map<String, Object> body = body(exchange);
            sendJson(exchange, 200, Models.toMap(clientService.login(text(body, "email"), text(body, "password"))));
            return;
        }
        if (parts.size() == 3 && "api".equals(parts.get(0)) && "client".equals(parts.get(1))) {
            long clientId = id(parts, 2);
            if ("GET".equals(method)) {
                sendJson(exchange, 200, Models.toMap(clientService.findById(clientId)));
                return;
            }
            if ("PUT".equals(method)) {
                Map<String, Object> body = body(exchange);
                Client client = clientService.updateProfile(clientId, text(body, "fullName"),
                        text(body, "passportData"), text(body, "phone"), text(body, "email"),
                        text(body, "password"));
                sendJson(exchange, 200, Models.toMap(client));
                return;
            }
        }
        if (parts.equals(List.of("api", "statistics")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("clients", clientService.findAll().size()));
            return;
        }
        throw notFound();
    }
}
