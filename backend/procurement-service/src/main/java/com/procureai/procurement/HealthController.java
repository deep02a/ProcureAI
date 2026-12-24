package com.procureai.procurement;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {
    record Health(String service, String status) {}

    @GetMapping("/api/v1/procurement/health")
    Health health(@Value("${spring.application.name}") String name) {
        return new Health(name, "UP");
    }
}
