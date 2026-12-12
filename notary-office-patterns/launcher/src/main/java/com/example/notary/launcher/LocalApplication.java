package com.example.notary.launcher;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class LocalApplication {

    private static final List<ServiceProcess> SERVICES = List.of(
            new ServiceProcess("client-service", 8081),
            new ServiceProcess("catalog-service", 8082),
            new ServiceProcess("notification-service", 8085),
            new ServiceProcess("application-service", 8083),
            new ServiceProcess("payment-service", 8084),
            new ServiceProcess("api-gateway", 8080));

    public static void main(String[] args) throws Exception {
        Path projectRoot = Path.of("").toAbsolutePath();
        String javaExecutable = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toString();
        List<Process> processes = new ArrayList<>();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> stopAll(processes)));
        try {
            for (ServiceProcess service : SERVICES) {
                Path jar = projectRoot.resolve(service.artifactId() + "/target/"
                        + service.artifactId() + "-1.0.0.jar");
                if (!Files.isRegularFile(jar)) {
                    throw new IllegalStateException("Не найден " + jar + ". Сначала выполните mvn clean package");
                }
                Process process = new ProcessBuilder(javaExecutable, "-jar", jar.toString())
                        .directory(projectRoot.toFile())
                        .inheritIO()
                        .start();
                processes.add(process);
                waitUntilReady(process, service.port());
            }
        } catch (Exception e) {
            stopAll(processes);
            throw e;
        }
        System.out.println("\nВсе микросервисы запущены. Приложение: http://localhost:8080");
        System.out.println("Для остановки нажмите Ctrl+C.");
        Thread.currentThread().join();
    }

    private static void waitUntilReady(Process process, int port) throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(500)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/health"))
                .timeout(Duration.ofSeconds(1)).GET().build();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (!process.isAlive()) {
                throw new IllegalStateException("Сервис на порту " + port + " завершился с кодом "
                        + process.exitValue());
            }
            try {
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    return;
                }
            } catch (IOException ignored) {
            }
            Thread.sleep(250);
        }
        throw new IllegalStateException("Сервис на порту " + port + " не отвечает на проверку готовности");
    }

    private static void stopAll(List<Process> processes) {
        for (int i = processes.size() - 1; i >= 0; i--) {
            Process process = processes.get(i);
            process.destroy();
            try {
                if (!process.waitFor(2, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }
    }

    private record ServiceProcess(String artifactId, int port) {
    }
}
