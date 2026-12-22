package com.procureai.auth.health;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class HealthService {
    private final String serviceName;

    public HealthService(@Value("${spring.application.name}") String serviceName) {
        this.serviceName = serviceName;
    }

    public HealthResponse getHealth() {
        return new HealthResponse(serviceName, "UP", "ProcureAI Auth Service is running");
    }
}
