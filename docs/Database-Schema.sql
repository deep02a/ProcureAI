-- ProcureAI | Lesson 8 | PostgreSQL design exercise
-- Run once with psql -X -f docs/Database-Schema.sql on a development server.
-- First provision four EMPTY databases named below and install pgvector on the server.
-- Each service owns its database. Use separate service credentials in the application.
-- Tenant-aware keys prevent mismatched links. Services must also scope reads and writes.
-- External IDs (actors, organisations outside auth, procurement IDs outside procurement)
-- require verified identity or service lookups. Check approval rights, order status,
-- receipt totals and line counts in the service. Serialize allocations per org/order line,
-- excluding rejected and superseded revisions, before committing an invoice decision.
\set ON_ERROR_STOP on

\connect auth_db
BEGIN;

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

COMMIT;

\connect procurement_db
BEGIN;

CREATE TABLE vendors (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL,
    status TEXT NOT NULL,
    email TEXT NOT NULL,
    UNIQUE (organization_id, id)
);

CREATE TABLE purchase_requests (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    requester_id BIGINT NOT NULL,
    department TEXT NOT NULL,
    reason TEXT NOT NULL,
    status TEXT NOT NULL,
    UNIQUE (organization_id, id)
);

CREATE TABLE purchase_request_items (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id BIGINT NOT NULL,
    description TEXT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    estimated_price NUMERIC(15,2) NOT NULL CHECK (estimated_price > 0 AND estimated_price <> 'NaN'),
    UNIQUE (organization_id, id, request_id),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, request_id)
        REFERENCES purchase_requests (organization_id, id)
);

CREATE TABLE request_approvals (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    decision TEXT NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
    reason TEXT NOT NULL,
    decided_at TIMESTAMPTZ NOT NULL,
    actor_role TEXT NOT NULL,
    old_status TEXT NOT NULL,
    new_status TEXT NOT NULL,
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, request_id)
        REFERENCES purchase_requests (organization_id, id)
);

CREATE TABLE purchase_orders (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vendor_id BIGINT NOT NULL,
    request_id BIGINT NOT NULL,
    status TEXT NOT NULL,
    UNIQUE (organization_id, id, request_id),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, vendor_id)
        REFERENCES vendors (organization_id, id),
    FOREIGN KEY (organization_id, request_id)
        REFERENCES purchase_requests (organization_id, id)
);

CREATE TABLE purchase_order_items (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL,
    request_item_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    agreed_price NUMERIC(15,2) NOT NULL CHECK (agreed_price > 0 AND agreed_price <> 'NaN'),
    request_id BIGINT NOT NULL,
    UNIQUE (organization_id, id, order_id),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, order_id, request_id)
        REFERENCES purchase_orders (organization_id, id, request_id),
    FOREIGN KEY (organization_id, request_item_id, request_id)
        REFERENCES purchase_request_items (organization_id, id, request_id)
);

CREATE TABLE goods_receipts (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    over_receipt_authorization TEXT,
    UNIQUE (organization_id, id, order_id),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, order_id)
        REFERENCES purchase_orders (organization_id, id)
);

CREATE TABLE goods_receipt_items (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    receipt_id BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    order_id BIGINT NOT NULL,
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, receipt_id, order_id)
        REFERENCES goods_receipts (organization_id, id, order_id),
    FOREIGN KEY (organization_id, order_item_id, order_id)
        REFERENCES purchase_order_items (organization_id, id, order_id)
);

CREATE INDEX orders_by_vendor ON purchase_orders (organization_id, vendor_id);

CREATE INDEX receipts_by_item ON goods_receipt_items (organization_id, order_item_id);

COMMIT;

\connect invoice_db
BEGIN;

CREATE TABLE invoices (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vendor_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    invoice_number TEXT NOT NULL CHECK (invoice_number = btrim(invoice_number) AND invoice_number <> ''),
    UNIQUE (organization_id, vendor_id, invoice_number),
    UNIQUE (organization_id, id)
);

CREATE TABLE invoice_revisions (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    invoice_id BIGINT NOT NULL,
    version INTEGER NOT NULL CHECK (version > 0),
    object_key TEXT NOT NULL,
    status TEXT NOT NULL,
    is_current BOOLEAN NOT NULL DEFAULT true,
    UNIQUE (organization_id, invoice_id, version),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, invoice_id)
        REFERENCES invoices (organization_id, id)
);

CREATE TABLE invoice_items (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    revision_id BIGINT NOT NULL,
    description TEXT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    billed_price NUMERIC(15,2) NOT NULL CHECK (billed_price > 0 AND billed_price <> 'NaN'),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, revision_id)
        REFERENCES invoice_revisions (organization_id, id)
);

CREATE TABLE invoice_allocations (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, item_id)
        REFERENCES invoice_items (organization_id, id)
);

CREATE TABLE invoice_discrepancies (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    revision_id BIGINT NOT NULL,
    kind TEXT NOT NULL,
    amount_in_paise BIGINT NOT NULL,
    detail TEXT NOT NULL,
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, revision_id)
        REFERENCES invoice_revisions (organization_id, id)
);

CREATE TABLE invoice_approvals (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    revision_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    decision TEXT NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
    reason TEXT NOT NULL,
    decided_at TIMESTAMPTZ NOT NULL,
    actor_role TEXT NOT NULL,
    old_status TEXT NOT NULL,
    new_status TEXT NOT NULL,
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, revision_id)
        REFERENCES invoice_revisions (organization_id, id)
);

CREATE TABLE invoice_audit_logs (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    revision_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    role TEXT NOT NULL,
    old_status TEXT NOT NULL,
    new_status TEXT NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    reason TEXT NOT NULL,
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, revision_id)
        REFERENCES invoice_revisions (organization_id, id)
);

CREATE UNIQUE INDEX one_current_revision ON invoice_revisions (organization_id, invoice_id) WHERE is_current;

CREATE INDEX allocations_by_line ON invoice_allocations (organization_id, order_item_id);

COMMIT;

\connect ai_db
BEGIN;

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE documents (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uploader_id BIGINT NOT NULL,
    object_key TEXT NOT NULL,
    title TEXT NOT NULL,
    version INTEGER NOT NULL CHECK (version > 0),
    UNIQUE (organization_id, id)
);

CREATE TABLE document_chunks (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id BIGINT NOT NULL,
    page INTEGER NOT NULL CHECK (page > 0),
    passage TEXT NOT NULL,
    embedding VECTOR NOT NULL,
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, document_id)
        REFERENCES documents (organization_id, id)
);

CREATE TABLE chat_sessions (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (organization_id, id)
);

CREATE TABLE chat_messages (
    organization_id BIGINT NOT NULL,
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id BIGINT NOT NULL,
    speaker TEXT NOT NULL,
    content TEXT NOT NULL,
    UNIQUE (organization_id, id),
    FOREIGN KEY (organization_id, session_id)
        REFERENCES chat_sessions (organization_id, id)
);

CREATE TABLE citations (
    organization_id BIGINT NOT NULL,
    message_id BIGINT NOT NULL,
    chunk_id BIGINT NOT NULL,
    FOREIGN KEY (organization_id, message_id)
        REFERENCES chat_messages (organization_id, id),
    FOREIGN KEY (organization_id, chunk_id)
        REFERENCES document_chunks (organization_id, id),
    PRIMARY KEY (message_id, chunk_id)
);

CREATE INDEX chunks_by_document ON document_chunks (organization_id, document_id, page);

COMMIT;
