package com.procureai.auth.account;

import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class RegistrationStore {
    private final EntityManager entities;
    private final JdbcTemplate jdbc;

    RegistrationStore(EntityManager entities, JdbcTemplate jdbc) {
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Transactional
    public void create(Organization organization, UserAccount admin) {
        entities.persist(organization);
        entities.persist(admin);
        // Make the JPA rows visible to the native insert on the same connection.
        entities.flush();

        int assigned = jdbc.update("""
            INSERT INTO user_roles (organization_id, user_id, role_id, assigned_at)
            SELECT ?, ?, id, CURRENT_TIMESTAMP FROM roles WHERE name = 'ADMIN'
            """, organization.getId(), admin.getId());
        if (assigned != 1) {
            throw new IllegalStateException("Expected one seeded ADMIN role");
        }
    }
}
