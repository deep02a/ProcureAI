package com.procureai.auth.account;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "organizations")
public class Organization {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String name;

    protected Organization() {}

    public Organization(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }
}
