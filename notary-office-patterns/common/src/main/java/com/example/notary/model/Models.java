package com.example.notary.model;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Models {

    private Models() {
    }

    public static Map<String, Object> toMap(Client client) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", client.getId());
        result.put("fullName", client.getFullName());
        result.put("passportData", client.getPassportData());
        result.put("phone", client.getPhone());
        result.put("email", client.getEmail());
        return result;
    }

    public static Client client(Object value) {
        Map<String, Object> map = map(value);
        return new Client(longValue(map, "id"), text(map, "fullName"), text(map, "passportData"),
                text(map, "phone"), text(map, "email"), text(map, "authData"));
    }

    public static Map<String, Object> toMap(Service service) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", service.getId());
        result.put("name", service.getName());
        result.put("description", service.getDescription());
        result.put("price", service.getPrice());
        result.put("pricingType", service.getPricingType().name());
        result.put("pricingTypeDisplay", service.getPricingType().getDisplayName());
        return result;
    }

    public static Service service(Object value) {
        Map<String, Object> map = map(value);
        return new Service(longValue(map, "id"), text(map, "name"), text(map, "description"),
                decimal(map, "price"), PricingType.valueOf(text(map, "pricingType")));
    }

    public static Map<String, Object> toMap(Application application) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", application.getId());
        result.put("clientId", application.getClientId());
        result.put("serviceId", application.getServiceId());
        result.put("status", application.getStatus().name());
        result.put("statusDisplay", application.getStatus().getDisplayName());
        result.put("note", application.getNote());
        result.put("createdAt", date(application.getCreatedAt()));
        return result;
    }

    public static Application application(Object value) {
        Map<String, Object> map = map(value);
        return new Application(longValue(map, "id"), longValue(map, "clientId"), longValue(map, "serviceId"),
                ApplicationStatus.valueOf(text(map, "status")), text(map, "note"),
                LocalDateTime.parse(text(map, "createdAt"), DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }

    public static Map<String, Object> toMap(Document document) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", document.getId());
        result.put("applicationId", document.getApplicationId());
        result.put("fileName", displayFileName(document.getFileUrl()));
        result.put("type", document.getType().name());
        result.put("typeDisplay", document.getType().getDisplayName());
        result.put("signed", document.isSigned());
        return result;
    }

    public static Map<String, Object> toMap(Payment payment) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", payment.getId());
        result.put("applicationId", payment.getApplicationId());
        result.put("amount", payment.getAmount());
        result.put("status", payment.getStatus().name());
        result.put("statusDisplay", payment.getStatus().getDisplayName());
        result.put("createdAt", date(payment.getCreatedAt()));
        return result;
    }

    public static Payment payment(Object value) {
        Map<String, Object> map = map(value);
        return new Payment(longValue(map, "id"), longValue(map, "applicationId"), decimal(map, "amount"),
                PaymentStatus.valueOf(text(map, "status")),
                LocalDateTime.parse(text(map, "createdAt"), DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }

    public static Map<String, Object> toMap(Notification notification) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", notification.getId());
        result.put("applicationId", notification.getApplicationId());
        result.put("type", notification.getType().getDisplayName());
        result.put("message", notification.getMessage());
        result.put("status", notification.getStatus().getDisplayName());
        result.put("createdAt", date(notification.getCreatedAt()));
        return result;
    }

    public static Map<String, Object> toMap(AuditEntry entry) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entry.getId());
        result.put("eventType", entry.getEventType());
        result.put("description", entry.getDescription());
        result.put("createdAt", date(entry.getCreatedAt()));
        return result;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> map(Object value) {
        if (!(value instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Ожидался JSON-объект");
        }
        return (Map<String, Object>) value;
    }

    private static Long longValue(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? null : new BigDecimal(value.toString()).longValue();
    }

    private static BigDecimal decimal(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? null : new BigDecimal(value.toString());
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }

    private static String date(LocalDateTime value) {
        return value.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    private static String displayFileName(String fileUrl) {
        String name = Path.of(fileUrl).getFileName().toString();
        return name.length() > 37 && name.charAt(36) == '-' ? name.substring(37) : name;
    }
}
