package com.procureai.auth.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RegistrationController {
    private final OrganizationRegistrationService registration;

    RegistrationController(OrganizationRegistrationService registration) {
        this.registration = registration;
    }

    record Created(String organizationId, String userId) {}

    @PostMapping(path = "/api/v1/auth/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Created register(@Valid @RequestBody RegistrationRequest request) {
        var result = registration.register(request.organizationName(), request.name(),
            request.email(), request.password());
        return new Created(result.organizationId().toString(), result.userId().toString());
    }
}
