package com.procureai.auth.account;

import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class OrganizationRegistrationService {
    public record RegisteredOrganization(Long organizationId, Long userId) {}

    private final PasswordEncoder passwords;
    private final RegistrationStore store;

    public OrganizationRegistrationService(PasswordEncoder passwords, RegistrationStore store) {
        this.passwords = passwords;
        this.store = store;
    }

    public RegisteredOrganization register(String organizationName, String name,
                                           String email, String password) {
        // BCrypt limits input by UTF-8 bytes. Never silently truncate a password.
        if (password == null || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must be nonblank and at most 72 UTF-8 bytes");
        }

        // Finish the expensive hash before opening the database transaction.
        String hash = passwords.encode(password);
        var organization = new Organization(organizationName);
        var admin = new UserAccount(organization, email, name, hash, "ACTIVE");
        store.create(organization, admin);
        return new RegisteredOrganization(organization.getId(), admin.getId());
    }
}
