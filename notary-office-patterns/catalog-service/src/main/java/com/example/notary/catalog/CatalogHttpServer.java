package com.example.notary.catalog;

import com.example.notary.http.ApiServer;
import com.example.notary.model.Models;
import com.example.notary.model.PricingType;
import com.example.notary.model.Service;
import com.example.notary.service.ServiceCatalogService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public final class CatalogHttpServer extends ApiServer {

    private final ServiceCatalogService catalogService;

    public CatalogHttpServer(int port, ServiceCatalogService catalogService) throws IOException {
        super(port);
        this.catalogService = catalogService;
    }

    @Override
    protected void route(HttpExchange exchange, String method, List<String> parts) throws Exception {
        if (parts.equals(List.of("api", "health")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("status", "ok", "service", "catalog-service"));
            return;
        }
        if (parts.size() >= 2 && "api".equals(parts.get(0)) && "services".equals(parts.get(1))) {
            if (parts.size() == 2 && "GET".equals(method)) {
                sendJson(exchange, 200, catalogService.listServices().stream().map(Models::toMap).toList());
                return;
            }
            if (parts.size() == 2 && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                Service service = catalogService.create(text(body, "name"), text(body, "description"),
                        number(body, "price"), pricingType(body));
                sendJson(exchange, 201, Models.toMap(service));
                return;
            }
            if (parts.size() == 3) {
                long serviceId = id(parts, 2);
                if ("GET".equals(method)) {
                    sendJson(exchange, 200, Models.toMap(catalogService.findById(serviceId)));
                    return;
                }
                if ("PUT".equals(method)) {
                    Map<String, Object> body = body(exchange);
                    Service service = catalogService.update(serviceId, text(body, "name"),
                            text(body, "description"), number(body, "price"), pricingType(body));
                    sendJson(exchange, 200, Models.toMap(service));
                    return;
                }
                if ("DELETE".equals(method)) {
                    catalogService.delete(serviceId);
                    sendJson(exchange, 200, Map.of("success", true));
                    return;
                }
            }
        }
        if (parts.equals(List.of("api", "statistics")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("services", catalogService.listServices().size()));
            return;
        }
        throw notFound();
    }

    private PricingType pricingType(Map<String, Object> body) {
        try {
            return PricingType.valueOf(text(body, "pricingType"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Неизвестный тип тарификации");
        }
    }
}
