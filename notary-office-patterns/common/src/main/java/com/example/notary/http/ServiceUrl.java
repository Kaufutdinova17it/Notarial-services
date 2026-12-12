package com.example.notary.http;

public final class ServiceUrl {

    private ServiceUrl() {
    }

    public static String of(String environmentVariable, int port) {
        return System.getenv().getOrDefault(environmentVariable, "http://127.0.0.1:" + port);
    }
}
