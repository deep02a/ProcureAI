package com.procureai.auth.account;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "users")
public class UserAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @NotBlank
    @Email
    private String email;

    @NotBlank
    private String name;

    @NotBlank
    @Column(name = "password_hash")
    private String passwordHash;

    @NotBlank
    private String status;

    protected UserAccount() {}

    public UserAccount(Organization organization, String email, String name,
                       String passwordHash, String status) {
        this.organization = organization;
        this.email = email;
        this.name = name;
        this.passwordHash = passwordHash;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    boolean isActive() {
        return "ACTIVE".equals(status);
    }

    String passwordHash() {
        return passwordHash;
    }
}
