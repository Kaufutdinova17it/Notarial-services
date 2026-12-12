package com.example.notary.gateway;

import com.example.notary.http.HttpApiClient;
import com.example.notary.http.ServiceUrl;
import com.example.notary.web.NotaryWebServer;

public class ApiGatewayApplication {

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0])
                : Integer.parseInt(System.getenv().getOrDefault("GATEWAY_PORT", "8080"));
        NotaryWebServer server = new NotaryWebServer(port,
                new HttpApiClient(ServiceUrl.of("CLIENT_SERVICE_URL", 8081)),
                new HttpApiClient(ServiceUrl.of("CATALOG_SERVICE_URL", 8082)),
                new HttpApiClient(ServiceUrl.of("APPLICATION_SERVICE_URL", 8083)),
                new HttpApiClient(ServiceUrl.of("PAYMENT_SERVICE_URL", 8084)),
                new HttpApiClient(ServiceUrl.of("NOTIFICATION_SERVICE_URL", 8085)));
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        System.out.println("API Gateway запущен: http://localhost:" + port);
        System.out.println("Кабинет нотариуса: notary / notary123");
        Thread.currentThread().join();
    }
}
