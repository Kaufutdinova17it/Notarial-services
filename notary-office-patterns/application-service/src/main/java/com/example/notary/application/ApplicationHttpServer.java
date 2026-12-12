package com.example.notary.application;

import com.example.notary.http.ApiException;
import com.example.notary.http.ApiServer;
import com.example.notary.model.Application;
import com.example.notary.model.ApplicationStatus;
import com.example.notary.model.Client;
import com.example.notary.model.Document;
import com.example.notary.model.Models;
import com.example.notary.model.Service;
import com.example.notary.repository.AuditLogRepository;
import com.example.notary.service.ApplicationService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ApplicationHttpServer extends ApiServer {

    private final ApplicationService applicationService;
    private final AuditLogRepository auditLogRepository;
    private final ClientCatalogClient clientCatalogClient;
    private final Path uploads;

    public ApplicationHttpServer(int port, ApplicationService applicationService,
                                 AuditLogRepository auditLogRepository,
                                 ClientCatalogClient clientCatalogClient, Path uploads) throws IOException {
        super(port);
        this.applicationService = applicationService;
        this.auditLogRepository = auditLogRepository;
        this.clientCatalogClient = clientCatalogClient;
        this.uploads = uploads;
        Files.createDirectories(uploads);
    }

    @Override
    protected void route(HttpExchange exchange, String method, List<String> parts) throws Exception {
        if (parts.equals(List.of("api", "health")) && "GET".equals(method)) {
            sendJson(exchange, 200, Map.of("status", "ok", "service", "application-service"));
            return;
        }
        if (parts.equals(List.of("api", "audit")) && "GET".equals(method)) {
            sendJson(exchange, 200, auditLogRepository.findAll().stream().map(Models::toMap).toList());
            return;
        }
        if (parts.equals(List.of("api", "statistics")) && "GET".equals(method)) {
            List<Application> applications = applicationService.findAll();
            int documents = applications.stream()
                    .mapToInt(application -> applicationService.getDocuments(application.getId()).size()).sum();
            sendJson(exchange, 200, Map.of("applications", applications.size(), "documents", documents,
                    "audit", auditLogRepository.findAll().size()));
            return;
        }
        if (parts.size() < 2 || !"api".equals(parts.get(0)) || !"applications".equals(parts.get(1))) {
            throw notFound();
        }
        if (parts.size() == 2) {
            if ("GET".equals(method)) {
                String clientId = queryParameter(exchange, "clientId");
                List<Application> applications = clientId == null ? applicationService.findAll()
                        : applicationService.findByClientId(Long.parseLong(clientId));
                sendJson(exchange, 200, applications.stream().map(Models::toMap).toList());
                return;
            }
            if ("POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                Application application = applicationService.createApplication(
                        number(body, "clientId").longValue(), number(body, "serviceId").longValue(),
                        text(body, "note"), sourceDocuments(body));
                sendJson(exchange, 201, Models.toMap(application));
                return;
            }
        }
        if (parts.size() < 3) {
            throw notFound();
        }
        long applicationId = id(parts, 2);
        if (parts.size() == 3) {
            switch (method) {
                case "GET" -> sendJson(exchange, 200, Models.toMap(applicationService.findById(applicationId)));
                case "PUT" -> sendJson(exchange, 200, Models.toMap(applicationService.updateNote(applicationId,
                        text(body(exchange), "note"))));
                case "DELETE" -> sendJson(exchange, 200,
                        Models.toMap(applicationService.cancel(applicationId)));
                default -> throw notFound();
            }
            return;
        }
        if (parts.size() == 4 && "status".equals(parts.get(3)) && "PATCH".equals(method)) {
            ApplicationStatus status = ApplicationStatus.valueOf(text(body(exchange), "status"));
            sendJson(exchange, 200, Models.toMap(applicationService.changeStatus(applicationId, status)));
            return;
        }
        if (parts.size() == 4 && "receive".equals(parts.get(3)) && "POST".equals(method)) {
            sendJson(exchange, 200, Models.toMap(applicationService.receiveDocuments(applicationId)));
            return;
        }
        if (parts.size() == 4 && "documents".equals(parts.get(3)) && "GET".equals(method)) {
            sendJson(exchange, 200, applicationService.getDocuments(applicationId).stream()
                    .map(Models::toMap).toList());
            return;
        }
        if (parts.size() >= 4 && "documents".equals(parts.get(3))) {
            routeDocuments(exchange, method, parts, applicationId);
            return;
        }
        throw notFound();
    }

    private void routeDocuments(HttpExchange exchange, String method, List<String> parts, long applicationId)
            throws Exception {
        if (parts.size() == 4 && "POST".equals(method)) {
            Map<String, Object> body = body(exchange);
            Path file = saveUploadedFile(text(body, "fileName"), text(body, "contentBase64"));
            try {
                Document document = applicationService.addSourceDocument(applicationId, file.toString());
                sendJson(exchange, 201, Models.toMap(document));
            } catch (RuntimeException e) {
                Files.deleteIfExists(file);
                throw e;
            }
            return;
        }
        if (parts.size() == 5 && "generate".equals(parts.get(4)) && "POST".equals(method)) {
            Application application = applicationService.findById(applicationId);
            if (application.getStatus() != ApplicationStatus.READY) {
                throw new IllegalStateException("Документ можно выдать только по заявке в статусе «Готова»");
            }
            String fileName = text(body(exchange), "fileName");
            if (fileName.isBlank()) {
                fileName = "notarial-document-" + applicationId + ".txt";
            }
            Path file = uploads.resolve(UUID.randomUUID() + "-" + safeFileName(fileName));
            Client client = clientCatalogClient.findClient(application.getClientId());
            Service service = clientCatalogClient.findService(application.getServiceId());
            String content = "НОТАРИАЛЬНАЯ КОНТОРА\n\nГотовый документ по заявке №" + applicationId
                    + "\nКлиент: " + client.getFullName() + "\nУслуга: " + service.getName()
                    + "\nОписание: " + application.getNote() + "\n";
            Files.writeString(file, content, StandardCharsets.UTF_8);
            sendJson(exchange, 201, Models.toMap(applicationService.issueReadyDocument(applicationId,
                    file.toString())));
            return;
        }
        if (parts.size() == 6) {
            long documentId = id(parts, 4);
            Document document = applicationService.findDocument(documentId);
            if (!document.getApplicationId().equals(applicationId)) {
                throw new ApiException(404, "Документ не найден в этой заявке");
            }
            if ("download".equals(parts.get(5)) && "GET".equals(method)) {
                sendFile(exchange, document);
                return;
            }
            if ("sign".equals(parts.get(5)) && "POST".equals(method)) {
                sendJson(exchange, 200, Models.toMap(applicationService.signDocument(applicationId, documentId)));
                return;
            }
            if ("DELETE".equals(method)) {
                applicationService.deleteSourceDocument(applicationId, documentId);
                Path file = Path.of(document.getFileUrl());
                if (file.startsWith(uploads)) {
                    Files.deleteIfExists(file);
                }
                sendJson(exchange, 200, Map.of("success", true));
                return;
            }
        }
        throw notFound();
    }

    private Path saveUploadedFile(String fileName, String encoded) throws IOException {
        if (fileName == null || fileName.isBlank() || encoded == null || encoded.isBlank()) {
            throw new IllegalArgumentException("Выберите файл для загрузки");
        }
        byte[] content;
        try {
            content = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Некорректное содержимое файла");
        }
        if (content.length > 8 * 1024 * 1024) {
            throw new IllegalArgumentException("Размер файла не должен превышать 8 МБ");
        }
        Path file = uploads.resolve(UUID.randomUUID() + "-" + safeFileName(fileName));
        Files.write(file, content);
        return file;
    }

    private String safeFileName(String fileName) {
        String name = Path.of(fileName).getFileName().toString();
        String safe = name.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        if (safe.isBlank()) {
            throw new IllegalArgumentException("Некорректное имя файла");
        }
        return safe;
    }

    private void sendFile(HttpExchange exchange, Document document) throws IOException {
        Path file = Path.of(document.getFileUrl());
        if (!Files.isRegularFile(file)) {
            throw new ApiException(404, "Файл документа не найден на диске");
        }
        byte[] bytes = Files.readAllBytes(file);
        String fileName = file.getFileName().toString();
        String disposition = "attachment; filename*=UTF-8''"
                + URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        sendBytes(exchange, 200, bytes, contentType(fileName), disposition);
    }

    private String queryParameter(HttpExchange exchange, String name) {
        String query = exchange.getRequestURI().getQuery();
        if (query != null) {
            for (String parameter : query.split("&")) {
                String[] pair = parameter.split("=", 2);
                if (pair.length == 2 && pair[0].equals(name)) {
                    return pair[1];
                }
            }
        }
        return null;
    }

    private String[] sourceDocuments(Map<String, Object> body) {
        Object value = body.get("sourceDocuments");
        if (!(value instanceof Iterable<?> iterable)) {
            return new String[0];
        }
        List<String> documents = new ArrayList<>();
        iterable.forEach(document -> documents.add(document.toString()));
        return documents.toArray(String[]::new);
    }
}
