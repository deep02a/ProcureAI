package com.procureai.auth.health;

public record HealthResponse(String service, String status, String message) {}
