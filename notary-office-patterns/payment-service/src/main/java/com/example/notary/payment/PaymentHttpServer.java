package com.example.notary.payment;

import com.example.notary.http.ApiServer;
import com.example.notary.model.Models;
import com.example.notary.patterns.behavioral.strategy.PricingContext;
import com.example.notary.service.PaymentService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public final class PaymentHttpServer extends ApiServer {

    private final PaymentService paymentService;

    public PaymentHttpServer(int port, PaymentService paymentService) throws IOException {
        super(port);
        this.paymentService = paymentService;
    }

    @Override
    protected void route(HttpExchange exchange, String method, List<String> parts) throws Exception {
        if (parts.equals(List.of("api", "health")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("status", "ok", "service", "payment-service"));
            return;
        }
        if (parts.equals(List.of("api", "statistics")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("payments", paymentService.findAll().size()));
            return;
        }
        if (parts.size() == 4 && "api".equals(parts.get(0)) && "payment".equals(parts.get(1))
                && "application".equals(parts.get(2)) && "GET".equals(method)) {
            sendJson(exchange, 200, paymentService.findByApplicationId(id(parts, 3)).stream()
                    .map(Models::toMap).toList());
            return;
        }
        if (parts.size() == 3 && "api".equals(parts.get(0)) && "payment".equals(parts.get(1))
                && "POST".equals(method)) {
            Map<String, Object> body = body(exchange);
            BigDecimal dealAmount = decimal(body, "dealAmount");
            PricingContext context = dealAmount == null ? PricingContext.EMPTY
                    : PricingContext.ofDealAmount(dealAmount);
            sendJson(exchange, 201, Models.toMap(paymentService.payForApplication(id(parts, 2), context)));
            return;
        }
        if (parts.size() == 4 && "api".equals(parts.get(0)) && "payment".equals(parts.get(1))
                && "status".equals(parts.get(3)) && "GET".equals(method)) {
            sendJson(exchange, 200, Models.toMap(paymentService.findById(id(parts, 2))));
            return;
        }
        throw notFound();
    }
}
