package com.example.notary.payment;

import com.example.notary.http.HttpApiClient;
import com.example.notary.model.Application;
import com.example.notary.model.Models;
import com.example.notary.model.Service;

public class ApplicationCatalogClient {

    private final HttpApiClient applicationService;
    private final HttpApiClient catalogService;

    public ApplicationCatalogClient(HttpApiClient applicationService, HttpApiClient catalogService) {
        this.applicationService = applicationService;
        this.catalogService = catalogService;
    }

    public Application findApplication(long id) {
        return Models.application(applicationService.get("/api/applications/" + id));
    }

    public Service findService(long id) {
        return Models.service(catalogService.get("/api/services/" + id));
    }
}
