package com.procureai.auth.health;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HealthServiceTest {
    @Test
    void usesConfiguredServiceName() {
        var service = new HealthService("auth-test");
        assertEquals("auth-test", service.getHealth().service());
    }
}
