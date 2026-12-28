package com.procureai.auth.account;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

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

    record Problem(String field, String message) {}
    record ValidationError(int status, String code, List<Problem> errors) {}

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ValidationError invalidFields(MethodArgumentNotValidException exception) {
        var errors = exception.getBindingResult().getFieldErrors().stream()
            .map(error -> new Problem(error.getField(), error.getDefaultMessage()))
            .toList();
        return new ValidationError(400, "VALIDATION_FAILED", errors);
    }

    @ExceptionHandler(OrganizationRegistrationService.InvalidPassword.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ValidationError invalidPassword(OrganizationRegistrationService.InvalidPassword exception) {
        return new ValidationError(400, "VALIDATION_FAILED",
            List.of(new Problem("password", exception.getMessage())));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ValidationError invalidBody() {
        return new ValidationError(400, "INVALID_BODY",
            List.of(new Problem("body", "Check the JSON format and field names")));
    }
}
