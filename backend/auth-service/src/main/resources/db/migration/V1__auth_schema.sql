CREATE TABLE organizations (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL
);

CREATE TABLE users (
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email TEXT NOT NULL,
    status TEXT NOT NULL,
    name TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    UNIQUE (organization_id, email),
    UNIQUE (organization_id, id)
);

CREATE TABLE roles (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL,
    UNIQUE (name)
);

CREATE TABLE user_roles (
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL,
    FOREIGN KEY (organization_id, user_id)
        REFERENCES users (organization_id, id),
    FOREIGN KEY (role_id) REFERENCES roles(id),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    UNIQUE (token_hash),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, user_id)
        REFERENCES users (organization_id, id)
);

CREATE TABLE invitations (
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    token_hash TEXT NOT NULL UNIQUE,
    UNIQUE (organization_id, id)
);

CREATE INDEX sessions_by_user ON refresh_tokens (organization_id, user_id);
