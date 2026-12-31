package com.procureai.auth.account;

import jakarta.validation.ConstraintViolationException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "AUTH_DB_TEST", matches = "true")
class OrganizationRegistrationTest {
    @Autowired OrganizationRegistrationService registration;
    @Autowired CredentialVerifier verifier;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    @Test
    @Transactional
    void createsAnActiveAdminWithAnEncodedPassword() {
        String password = "é".repeat(36); // Exactly 72 UTF-8 bytes
        var result = registration.register("Example", "Alex", "alex@example.org", password);

        var hashes = jdbc.queryForList("""
            SELECT u.password_hash FROM users u
            JOIN user_roles ur ON ur.organization_id = u.organization_id AND ur.user_id = u.id
            JOIN roles r ON r.id = ur.role_id
            WHERE u.organization_id = ? AND u.id = ? AND u.status = 'ACTIVE' AND r.name = 'ADMIN'
            """, String.class, result.organizationId(), result.userId());

        assertThat(hashes).hasSize(1);
        String hash = hashes.getFirst();
        assertThat(hash).isNotEqualTo(password);
        assertThat(passwords.matches(password, hash)).isTrue();
        assertThat(passwords.matches("wrong password", hash)).isFalse();

        var second = registration.register("Different company", "Alex", "alex@example.org", password);
        String otherHash = jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?",
            String.class, second.userId());
        assertThat(second.organizationId()).isNotEqualTo(result.organizationId());
        assertThat(otherHash).isNotNull().isNotEqualTo(hash);
        assertThat(passwords.matches(password, otherHash)).isTrue();
    }

    @Test
    @Transactional
    void verifiesThePasswordOnlyWithinTheSelectedOrganization() {
        String email = "alex@example.org";
        String firstPassword = "é".repeat(36); // Exactly 72 UTF-8 bytes
        String secondPassword = "second example password";
        var first = registration.register("Acme", "Alex", email, firstPassword);
        var second = registration.register("Beacon", "Alex", email, secondPassword);

        assertThat(verifier.verify(first.organizationId(), email, firstPassword))
            .contains(new CredentialVerifier.VerifiedAccount(first.organizationId(), first.userId()));
        assertThat(verifier.verify(second.organizationId(), email, firstPassword)).isEmpty();
        assertThat(verifier.verify(second.organizationId(), email, secondPassword))
            .contains(new CredentialVerifier.VerifiedAccount(second.organizationId(), second.userId()));
        assertThat(verifier.verify(first.organizationId(), email, firstPassword + "x")).isEmpty();
        assertThat(verifier.verify(first.organizationId(), "unknown@example.org", firstPassword)).isEmpty();
    }

    @Test
    void invalidAdminRollsBackTheNewOrganization() {
        // No test transaction here. The store must roll back its own insert.
        String company = "Example-" + UUID.randomUUID();
        assertThatThrownBy(() -> registration.register(company, "Alex", "bad-email", "example test password"))
            .isInstanceOf(ConstraintViolationException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM organizations WHERE name = ?",
            Long.class, company)).isZero();
    }
}
