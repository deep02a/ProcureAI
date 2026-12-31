# ProcureAI

**Purchase requests, invoice verification and policy-backed approvals in one workflow.**

ProcureAI is a planned web application for teams that buy goods from vendors. It tracks what was ordered, what arrived and what the vendor billed. When the numbers disagree, a reviewer can inspect the difference, read the relevant contract or policy and record a decision.

> **Status · Day 7, Lesson 1** — The [gateway lab](backend/api-gateway/README.md#day-6-registration-lab) creates an organization and its first admin. [Auth](backend/auth-service/README.md#credential-verification) can now verify an active account’s password within a selected organization. The HTTP login route, token issuance and purchase operations are still planned.

[Demo scenario](#demo-scenario) · [Architecture](#architecture) · [Technology stack](#technology-stack) · [Development setup](#development-setup) · [Release checklist](#release-checklist)

## Demo scenario

An engineering team needs 10 laptops. The procurement manager approves the request and issues order `PO-1001` to ABC Computers. All 10 arrive. Invoice `INV-101` charges ₹5,000 more per laptop than the agreed price.

| Record | Quantity | Unit price | Total |
| --- | ---: | ---: | ---: |
| Purchase order | 10 ordered | ₹50,000 | ₹5,00,000 |
| Goods receipt | 10 received | — | — |
| Vendor invoice | 10 billed | ₹55,000 | ₹5,50,000 |
| **Difference** | **0 units** | **₹5,000** | **₹50,000 (10%)** |

This comparison is called **three-way matching**. The purchase order establishes the agreed price, the receipt confirms delivery and the invoice states what the vendor wants to be paid. The example excludes taxes, shipping and discounts.

1. Java calculates the difference using `BigDecimal` and flags the invoice.
2. The AI service retrieves the organisation’s purchasing policy and explains which approval rule applies.
3. n8n emails the finance manager a link to the review screen.
4. The manager approves the exception or requests a corrected invoice. ProcureAI records the actor, time, decision and reason.
5. n8n sends the outcome to the vendor. Payment execution is outside the MVP.

**Example question** — Why was INV-101 flagged?

> All 10 laptops were delivered. The vendor billed ₹5,50,000 against an approved ₹5,00,000, a 10% increase. The sample policy requires finance review for increases above 5%.
>
> Source — Sample Procurement Policy, section 4.2, page 7.

The 5% threshold belongs to the fictional policy used in this demo. If no relevant policy is available, the assistant should show the verified figures and say it could not establish the applicable rule.

## Roles and permissions

| Role | Main responsibilities |
| --- | --- |
| Admin | Set up the organisation, invite users, assign roles and manage policy documents. |
| Employee | Submit purchase requests and track their status. |
| Procurement manager | Maintain vendors, review requests, issue orders and record deliveries. |
| Finance manager | Review extracted invoice fields, inspect discrepancies and record approval decisions. |

Every record and document belongs to an organisation. The backend derives organisation membership from the authenticated user and checks permissions on each operation. A notification link opens the review screen and carries no approval authority.

## Architecture

The MVP has four Spring Boot business services behind one gateway. A separate Next.js application provides the user interface.

```mermaid
flowchart TD
    UI["Next.js web app"] --> GW["API gateway"]
    GW --> AUTH["Auth service"]
    GW --> PO["Procurement service"]
    GW --> INV["Invoice service"]
    GW --> AI["AI service"]
    INV -->|Order and receipt lookup| PO
    PO --> CACHE["Redis"]
    INV --> FILES["Document storage"]
    INV -->|Invoice events| K["Kafka"]
    K --> AI
    AI --> V["PostgreSQL with pgvector"]
    AI --> LLM["Language model"]
    AI -->|Explanation ready| K
    K --> W["Automation consumer"]
    W -->|Webhook| N["n8n"]
    N --> MAIL["Email notifications"]
```

| Application | Local port | Responsibilities and owned data |
| --- | ---: | --- |
| Next.js | 3000 | Dashboard, forms, reviews and AI assistant |
| API gateway | 8080 | Route browser requests and apply shared request checks |
| Auth service | 8081 | Organisations, users, roles, sessions and refresh tokens |
| Procurement service | 8082 | Vendors, purchase requests, purchase orders and goods receipts |
| Invoice service | 8083 | Uploads, extracted fields, match results, review decisions and audit history |
| AI service | 8084 | Policy documents, searchable passages, embeddings and cited explanations |

Each business service owns its PostgreSQL data. For local development, separate databases can share one PostgreSQL instance. The invoice service requests order and receipt data through the procurement API. The automation consumer can run inside the invoice service for the MVP.

### How AI and automation work together

**Retrieval-augmented generation (RAG)** gives the language model relevant excerpts from company documents. Spring AI splits policies and contracts into passages, retains page and section references, and stores a numerical representation of each passage in pgvector. At question time, retrieval is restricted to documents the user may read. The model receives those excerpts alongside verified invoice facts.

**Kafka** carries events between services. An event ID lets a consumer recognise retries. If the explanation fails, the invoice stays available for manual review. After a bounded retry period, notify the reviewer with the verified figures alone.

**n8n** handles email delivery, reminders and optional daily summaries. Spring Boot validates decisions and writes the audit history. A repeated event must not create a second review or send another initial notification.

## Technology stack

| Area | Planned technologies | Purpose |
| --- | --- | --- |
| Web | Next.js App Router, TypeScript, Tailwind CSS, shadcn/ui, Axios | Forms, dashboards and API calls |
| Backend | Java 21, Maven, Spring Boot, Spring Cloud Gateway | Build services and route REST requests |
| Identity | Spring Security, BCrypt, JWT, HTTP-only cookies | Password hashing, access and refresh tokens, role checks and CSRF protection |
| Persistence | PostgreSQL, Spring Data JPA, Hibernate | Transactions, relationships, queries and indexes |
| Documents | Tesseract OCR, MinIO locally or Amazon S3 in the cloud | Extract text from scans and store originals |
| AI | Spring AI, pgvector, Gemini or OpenAI | Embeddings, retrieval and cited answers |
| Messaging and caching | Apache Kafka, Redis | Asynchronous processing and frequently accessed vendor data |
| Automation | n8n, webhooks, email | Review requests, reminders and decision notifications |
| API and testing | OpenAPI, Swagger UI, JUnit, Mockito, Testcontainers | Document endpoints and test business rules and integrations |
| Delivery | Docker, Docker Compose, GitHub Actions, AWS | Local infrastructure, automated checks, container builds and deployment |

The model provider and AWS hosting configuration remain open decisions. The MVP needs one working provider.

## Example API contracts

These examples describe the proposed gateway interface. Amounts are in INR for the demo.

### Submit a purchase request

`POST /api/purchase-requests`

```json
{
  "product": "Dell Laptop",
  "quantity": 10,
  "unitPrice": 50000,
  "department": "Engineering",
  "reason": "New employee onboarding"
}
```

Expected response after submission, before approval

```json
{
  "requestId": "PR-1001",
  "totalAmount": 500000,
  "currency": "INR",
  "status": "PENDING_APPROVAL"
}
```

### Inspect an invoice match

`GET /api/invoices/INV-101/match`

```json
{
  "invoiceId": "INV-101",
  "purchaseOrderId": "PO-1001",
  "quantityMatched": true,
  "priceMatched": false,
  "expectedAmount": 500000,
  "invoiceAmount": 550000,
  "discrepancy": 50000,
  "currency": "INR",
  "status": "FLAGGED"
}
```

### Publish a discrepancy event

The invoice service emits this example message after it saves the match result.

```json
{
  "eventId": "EVT-1001",
  "eventType": "INVOICE_DISCREPANCY_DETECTED",
  "organizationId": 1,
  "invoiceId": "INV-101",
  "discrepancy": 50000,
  "currency": "INR"
}
```

## Frontend screens

| Area | Screens and actions |
| --- | --- |
| Access | Register an organisation, log in and manage users and roles |
| Dashboard | Review spending, pending requests, flagged invoices and recent activity |
| Procurement | Manage vendors, purchase requests, orders and goods receipts |
| Finance | Upload invoices, correct OCR fields, compare records and review approval history |
| Knowledge | Upload policies, ask questions and inspect the passages behind answers |

## Development setup

Prepare the local tools and write the sample policy and invoice fixtures. Application startup commands will be added after the service scaffolding and Compose configuration have been tested.

On Windows, install JDK 21, Maven, Git, Node.js with npm and Docker Desktop with Compose. Start Docker Desktop and check the tools in PowerShell.

```powershell
java -version
mvn -version
git --version
node --version
npm --version
docker --version
docker compose version
```

### Proposed repository layout

| Path | Contents |
| --- | --- |
| `frontend/` | Next.js application |
| `backend/api-gateway/` | Gateway configuration and routes |
| `backend/auth-service/` | Identity and organisation membership |
| `backend/procurement-service/` | Vendor, order and delivery workflows |
| `backend/invoice-service/` | OCR, matching, decisions and automation consumer |
| `backend/ai-service/` | Document ingestion, retrieval and answer generation |
| `infra/` | Compose configuration, database initialisation and deployment files |
| `workflows/` | n8n workflow exports with credentials removed |
| `fixtures/` | Fictional orders, receipts, invoices and sample policies |
| `docs/` | Requirements, architecture, database design, API contracts, project context and decisions |
| `.github/workflows/` | Automated tests, builds and deployment jobs |

### Planned configuration and deployment

1. Document required settings in `.env.example` using placeholders. Keep real database passwords, token keys, model credentials and webhook secrets outside Git.
2. Start PostgreSQL with pgvector, Kafka, Redis, object storage and n8n locally with Compose.
3. Configure the frontend gateway URL, cookie settings, allowed origins, CSRF handling and service connections. Use fictional documents and a test inbox for the demo.
4. Run backend tests and the frontend build in GitHub Actions. Build versioned container images after checks pass.
5. Deploy the selected images to AWS. Configure HTTPS, private infrastructure connections and persistent storage. Import the n8n workflow and connect its credentials.
6. Check service health, run the laptop scenario and record the deployed revision. Keep the previous working image versions and a database recovery plan for rollback.

## Release checklist

- [ ] A clean checkout can start using documented commands and example configuration.
- [ ] An employee can submit a request and a procurement manager can issue an order and record receipt.
- [ ] A matching invoice passes the comparison. A price mismatch, quantity mismatch or duplicate is identified.
- [ ] An unreadable scan can be corrected before matching.
- [ ] The sample discrepancy is ₹50,000 and the cited policy passage supports the explanation.
- [ ] Missing evidence produces an explicit limitation. An AI outage leaves manual review available.
- [ ] A user cannot view another organisation’s invoices or retrieve its policy passages.
- [ ] Replaying a Kafka event does not duplicate the review or initial email.
- [ ] Finance approval and rejection both produce an audit entry and the appropriate notification.
- [ ] CI passes and the deployed demo completes the same workflow as the local build.

## Future enhancements

Protect the full purchase-to-review demo if time runs short. Defer extra dashboard charts, daily email summaries and support for additional invoice layouts first.

Later work can include vendor quotation comparisons, multi-level approval rules, Google OAuth, advanced fraud detection, transactional outbox delivery, circuit breakers, Prometheus and Grafana dashboards, Kubernetes and infrastructure as code.
