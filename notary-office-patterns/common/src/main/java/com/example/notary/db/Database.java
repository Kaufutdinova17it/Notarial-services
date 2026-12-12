package com.example.notary.db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

public final class Database {

    private static final Map<String, Database> INSTANCES = new HashMap<>();

    private final Connection connection;

    private Database(String name, String[] schema) {
        try {
            String type = System.getenv().getOrDefault("DB_TYPE", "postgresql").toLowerCase();
            this.connection = switch (type) {
                case "postgresql" -> openPostgreSql(name);
                case "h2" -> openH2(name);
                default -> throw new IllegalArgumentException("DB_TYPE должен быть postgresql или h2");
            };
            initSchema(schema);
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось инициализировать базу данных " + name, e);
        }
    }

    public static Database getInstance(String name, String... schema) {
        synchronized (INSTANCES) {
            return INSTANCES.computeIfAbsent(name, key -> new Database(key, schema));
        }
    }

    public Connection getConnection() {
        return connection;
    }

    private Connection openPostgreSql(String name) throws Exception {
        Class.forName("org.postgresql.Driver");
        String service = switch (name) {
            case "clientdb" -> "client";
            case "catalogdb" -> "catalog";
            case "applicationdb" -> "application";
            case "paymentdb" -> "payment";
            case "notificationdb" -> "notification";
            default -> throw new IllegalArgumentException("Неизвестная база данных " + name);
        };
        String serverUrl = System.getenv().getOrDefault("POSTGRES_SERVER_URL",
                "jdbc:postgresql://localhost:5432");
        if (serverUrl.endsWith("/")) {
            serverUrl = serverUrl.substring(0, serverUrl.length() - 1);
        }
        String url = System.getenv().getOrDefault(service.toUpperCase() + "_DB_URL",
                serverUrl + "/notary_" + service);
        String user = System.getenv().getOrDefault("POSTGRES_USER", "postgres");
        String password = System.getenv().getOrDefault("POSTGRES_PASSWORD", "");
        return DriverManager.getConnection(url, user, password);
    }

    private Connection openH2(String name) throws Exception {
        Class.forName("org.h2.Driver");
        Path dataDirectory = Path.of(System.getenv().getOrDefault("NOTARY_DATA_DIR", "data"));
        Files.createDirectories(dataDirectory);
        String databasePath = dataDirectory.resolve(name).toAbsolutePath().toString().replace('\\', '/');
        return DriverManager.getConnection("jdbc:h2:" + databasePath, "sa", "");
    }

    private void initSchema(String[] schema) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String sql : schema) {
                statement.execute(sql);
            }
        }
    }
}
