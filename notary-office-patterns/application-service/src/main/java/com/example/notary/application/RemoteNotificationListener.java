package com.example.notary.application;

import com.example.notary.http.HttpApiClient;
import com.example.notary.model.Application;
import com.example.notary.model.Client;
import com.example.notary.model.Models;
import com.example.notary.patterns.behavioral.observer.ApplicationEvent;
import com.example.notary.patterns.behavioral.observer.ApplicationListener;
import com.example.notary.repository.ApplicationRepository;

import java.util.LinkedHashMap;
import java.util.Map;

public class RemoteNotificationListener implements ApplicationListener {

    private final HttpApiClient notificationService;
    private final ClientCatalogClient clientCatalogClient;
    private final ApplicationRepository applicationRepository;

    public RemoteNotificationListener(HttpApiClient notificationService,
                                      ClientCatalogClient clientCatalogClient,
                                      ApplicationRepository applicationRepository) {
        this.notificationService = notificationService;
        this.clientCatalogClient = clientCatalogClient;
        this.applicationRepository = applicationRepository;
    }

    @Override
    public void onApplicationEvent(ApplicationEvent event) {
        try {
            Application application = applicationRepository.findById(event.getApplicationId())
                    .orElseThrow(() -> new IllegalArgumentException("Заявка не найдена"));
            Client client = clientCatalogClient.findClient(event.getClientId());
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", event.getType().name());
            payload.put("details", event.getDetails());
            payload.put("occurredAt", event.getOccurredAt().toString());
            payload.put("application", Models.toMap(application));
            payload.put("client", Models.toMap(client));
            notificationService.post("/api/events/applications", payload);
        } catch (RuntimeException e) {
            System.err.println("Не удалось передать событие в NotificationService: " + e.getMessage());
        }
    }
}
