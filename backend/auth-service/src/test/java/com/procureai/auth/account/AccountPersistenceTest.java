package com.procureai.auth.account;

import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "AUTH_DB_TEST", matches = "true")
class AccountPersistenceTest {
    @Autowired EntityManager em;
    @Autowired UserAccountRepository accounts;
    @Autowired JdbcTemplate jdbc;

    private Organization company(String name) {
        Organization org = new Organization(name);
        em.persist(org);
        return org;
    }

    private UserAccount employee(Organization org, String email) {
        return new UserAccount(org, email, "Alex", "test-hash", "ACTIVE");
    }

    @Test
    void scopesEmailLookupToCompany() {
        Organization a = company("A");
        Organization b = company("B");
        String email = "alex@example.org";
        Long first = accounts.save(employee(a, email)).getId();
        Long second = accounts.save(employee(b, email)).getId();
        em.flush();
        em.clear();
        assertThat(first).isNotEqualTo(second);
        assertThat(accounts.findByOrganizationIdAndEmail(a.getId(), email))
            .map(UserAccount::getId).contains(first);
        assertThat(accounts.findByOrganizationIdAndEmail(b.getId(), email))
            .map(UserAccount::getId).contains(second);
    }

    @Test
    void rejectsDuplicateWithinCompany() {
        Organization org = company("A");
        accounts.save(employee(org, "alex@example.org"));
        assertThatThrownBy(() -> accounts.save(employee(org, "alex@example.org")))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsMalformedEmail() {
        Organization org = company("A");
        assertThatThrownBy(() -> accounts.save(employee(org, "bad-email")))
            .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void includesDefaultRoles() {
        assertThat(jdbc.queryForList("select name from roles", String.class))
            .contains("ADMIN", "EMPLOYEE", "PROCUREMENT_MANAGER", "FINANCE_MANAGER");
    }
}
