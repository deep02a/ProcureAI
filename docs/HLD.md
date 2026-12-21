# ProcureAI high-level design

Day 2 proposal · [Requirements](SRS.md) · [Implementation design](LLD.md)

## System boundaries

```mermaid
flowchart TD
    Web[Next.js 3000] --> Gateway[Spring Cloud Gateway 8080]
    Gateway --> Auth[Auth 8081]
    Gateway --> Procurement[Procurement 8082]
    Gateway --> Invoice[Invoice 8083]
    Gateway --> AI[AI 8084]
    Auth --> A[(auth_db)]
    Procurement --> P[(procurement_db)]
    Invoice --> I[(invoice_db)]
    AI --> V[(ai_db with pgvector)]
    Invoice -->|Order and receipt lookup| Procurement
    Invoice --> Storage[MinIO or S3]
    AI --> Storage
    Invoice --> Kafka
    Kafka --> AI
    Kafka --> Consumer[Automation consumer in Invoice]
    Consumer --> n8n --> Email
    AI --> LLM
    Procurement --> Redis
```

The browser calls the gateway. Each service verifies identity, organisation and permissions. Auth owns membership and sessions. Procurement owns requests, vendors, orders and receipts. Invoice owns billed quantities and approval history. AI retrieves permitted evidence and cites sources. Finance makes the final decision.

One local PostgreSQL instance can host four databases with separate credentials. Share identifiers through authenticated APIs or events. Restrict file access by organisation and scope cache keys by tenant. Use current order and receipt data for matching.

## Failure behaviour

- If Procurement is unavailable, hold invoice matching for retry. Never interpret missing receipt data as a successful match.
- A slow model or missing evidence leaves manual review available. Request creation has no dependency on AI.
- A Kafka outage can interrupt notifications after an invoice commits. Plan durable retry or reconciliation and deduplicate by event ID. A transactional outbox is one possible implementation.
- A notification opens the review page. The backend independently validates every decision.

## Planned repository layout

One Git repository keeps related contract and implementation changes together. Each backend directory is an independent Maven application with its own pom.xml, wrapper, tests and build output.

```text
ProcureAI/
├── backend/
│   ├── api-gateway/
│   ├── auth-service/
│   ├── procurement-service/
│   ├── invoice-service/
│   └── ai-service/
├── frontend/           Next.js and TypeScript
├── infra/              Compose, database provisioning and deployment
├── workflows/          n8n exports without credentials
├── fixtures/           Fictional examples for tests and demos
├── docs/               Requirements and designs
├── .github/workflows/  Build and test jobs
├── .env.example        Placeholder values only
└── README.md
```
