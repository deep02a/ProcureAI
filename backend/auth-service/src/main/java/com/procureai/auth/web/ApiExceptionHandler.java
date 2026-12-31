package com.procureai.auth.web;

import com.procureai.auth.account.OrganizationRegistrationService.InvalidPassword;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {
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

    @ExceptionHandler(InvalidPassword.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ValidationError invalidPassword(InvalidPassword exception) {
        return new ValidationError(400, "VALIDATION_FAILED",
            List.of(new Problem("password", exception.getMessage())));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ValidationError invalidBody() {
        // Parser exceptions can contain submitted values. Return only a safe hint.
        return new ValidationError(400, "INVALID_BODY",
            List.of(new Problem("body", "Check the JSON format and field names")));
    }
}
