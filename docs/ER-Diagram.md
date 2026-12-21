# ProcureAI · Entity relationship diagrams

Day 2 · Lesson 7 · Proposed logical model for the [MVP requirements](SRS.md)

Read each line from left to right. The parent end `||` means exactly one. The child end `o{` means zero or more and `|{` means one or more. PK identifies a row. FK marks a local foreign key. REF marks an ID verified through another service or a trusted identity. Multiple PK fields form one composite key.

Each diagram represents one database. For readability, tenant tables implicitly carry organization_id. Enforce tenant equality on local relationships using composite references and scope every external lookup to the authenticated organisation. Roles are shared definitions. Types and attributes are illustrative. SQL constraints follow in Lesson 8.

## Identity · auth_db

A user belongs to one organisation. The junction table prevents duplicate role assignments. Deactivate accounts while retaining their identifiers for audit history.

```mermaid
erDiagram
    organizations ||--o{ users : employs
    organizations ||--o{ invitations : issues
    users ||--o{ user_roles : holds
    roles ||--o{ user_roles : defines
    users ||--o{ refresh_tokens : owns
    organizations {
        bigint id PK
        string name
    }
    users {
        bigint id PK
        bigint organization_id FK
        string email
        string status
    }
    roles {
        bigint id PK
        string name
    }
    user_roles {
        bigint user_id PK, FK
        bigint role_id PK, FK
        timestamp assigned_at
    }
    refresh_tokens {
        bigint id PK
        bigint user_id FK
        string token_hash
        timestamp expires_at
    }
    invitations {
        bigint id PK
        bigint organization_id FK
        string email
        timestamp expires_at
    }
```

## Purchasing · procurement_db

Each issued order draws from one approved request and one active vendor. Keep product descriptions on lines for the MVP. Validate that each ordered item belongs to the source request and each receipt line to the same order as its receipt. Approval records retain actor, role, time, reason and status changes.

```mermaid
erDiagram
    vendors ||--o{ purchase_orders : receives
    purchase_requests ||--|{ purchase_request_items : contains
    purchase_requests ||--o{ request_approvals : records
    purchase_requests ||--o{ purchase_orders : authorises
    purchase_orders ||--|{ purchase_order_items : contains
    purchase_request_items ||--o{ purchase_order_items : sources
    purchase_orders ||--o{ goods_receipts : receives
    goods_receipts ||--|{ goods_receipt_items : contains
    purchase_order_items ||--o{ goods_receipt_items : fulfils
    vendors {
        bigint id PK
        string name
        string status
    }
    purchase_requests {
        bigint id PK
        bigint requester_id "REF"
        string department
        string reason
        string status
    }
    purchase_request_items {
        bigint id PK
        bigint request_id FK
        string description
        int quantity
        decimal estimated_price
    }
    request_approvals {
        bigint id PK
        bigint request_id FK
        bigint actor_id "REF"
        string decision
        string reason
        timestamp decided_at
    }
    purchase_orders {
        bigint id PK
        bigint vendor_id FK
        bigint request_id FK
        string status
    }
    purchase_order_items {
        bigint id PK
        bigint order_id FK
        bigint request_item_id FK
        int quantity
        decimal agreed_price
    }
    goods_receipts {
        bigint id PK
        bigint order_id FK
        timestamp received_at
    }
    goods_receipt_items {
        bigint id PK
        bigint receipt_id FK
        bigint order_item_id FK
        int quantity
    }
```

## Verification · invoice_db

Use one invoice per organisation, vendor and invoice number. A corrected file becomes a revision. Only one revision can be current. Allow zero items while OCR runs. Require matched order lines before approval. Decisions and discrepancies belong to the exact revision reviewed.

```mermaid
erDiagram
    invoices ||--|{ invoice_revisions : tracks
    invoice_revisions ||--o{ invoice_items : contains
    invoice_items ||--o{ invoice_allocations : claims
    invoice_revisions ||--o{ invoice_discrepancies : flags
    invoice_revisions ||--o{ invoice_approvals : records
    invoice_revisions ||--o{ invoice_audit_logs : logs
    invoices {
        bigint id PK
        bigint vendor_id "REF"
        bigint order_id "REF"
        string invoice_number
    }
    invoice_revisions {
        bigint id PK
        bigint invoice_id FK
        int version
        string object_key
        string status
    }
    invoice_items {
        bigint id PK
        bigint revision_id FK
        string description
        int quantity
        decimal billed_price
    }
    invoice_allocations {
        bigint id PK
        bigint item_id FK
        bigint order_item_id "REF"
        int quantity
    }
    invoice_discrepancies {
        bigint id PK
        bigint revision_id FK
        string kind
        bigint amount_in_paise
    }
    invoice_approvals {
        bigint id PK
        bigint revision_id FK
        bigint actor_id "REF"
        string decision
        string reason
        timestamp decided_at
    }
    invoice_audit_logs {
        bigint id PK
        bigint revision_id FK
        bigint actor_id "REF"
        string role
        string old_status
        string new_status
        timestamp recorded_at
    }
```

## Policy evidence · ai_db

Store a separate document record for each uploaded version. Retrieve only authorised chunks. Each citation links a response to a passage and page. Responses without evidence must say so. Store the original files in object storage.

```mermaid
erDiagram
    documents ||--o{ document_chunks : contains
    chat_sessions ||--o{ chat_messages : contains
    chat_messages ||--o{ citations : cites
    document_chunks ||--o{ citations : supports
    documents {
        bigint id PK
        bigint uploader_id "REF"
        string object_key
        string title
        int version
    }
    document_chunks {
        bigint id PK
        bigint document_id FK
        int page
        string passage
        vector embedding
    }
    chat_sessions {
        bigint id PK
        bigint user_id "REF"
        timestamp created_at
    }
    chat_messages {
        bigint id PK
        bigint session_id FK
        string speaker
        string content
    }
    citations {
        bigint message_id PK, FK
        bigint chunk_id PK, FK
    }
```

## Follow one order line across services

Auth establishes the requester and reviewer IDs. Procurement owns the vendor, order, agreed unit price and receipt totals. Invoice verifies the vendor and order through Procurement and stores logical references. For simplicity this model assumes one order per invoice. Multiple invoices may refer to that order.

| Order line | Ordered | Received so far | Already allocated | Available |
| --- | ---: | ---: | ---: | ---: |
| 42 · keyboards | 100 | 80 | 50 | 30 |

For each line, available units equal the smaller of ordered and received units minus other active allocations. A new bill for 40 exceeds availability by 10. At ₹1,000 each, ₹10,000 lacks delivery evidence. Block full approval even if the price matches.

Serialise allocation changes per organisation and order line, recheck availability and commit allocations together. Exclude rejected and superseded versions. Check the billed price separately against the agreed price. For increases through 5%, procurement reviews first. Above 5%, require finance approval. Finance retains final authority. AI and email links cannot approve invoices.
