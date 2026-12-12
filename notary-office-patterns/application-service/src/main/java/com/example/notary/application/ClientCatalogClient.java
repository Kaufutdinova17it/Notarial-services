package com.example.notary.application;

import com.example.notary.http.HttpApiClient;
import com.example.notary.model.Client;
import com.example.notary.model.Models;
import com.example.notary.model.Service;

public class ClientCatalogClient {

    private final HttpApiClient clientService;
    private final HttpApiClient catalogService;

    public ClientCatalogClient(HttpApiClient clientService, HttpApiClient catalogService) {
        this.clientService = clientService;
        this.catalogService = catalogService;
    }

    public Client findClient(long id) {
        return Models.client(clientService.get("/api/client/" + id));
    }

    public Service findService(long id) {
        return Models.service(catalogService.get("/api/services/" + id));
    }
}
