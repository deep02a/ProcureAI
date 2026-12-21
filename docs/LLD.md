# ProcureAI low-level design

Day 2 proposal · [Architecture](HLD.md) · [API contracts](API-Contracts.md) · [ER diagrams](ER-Diagram.md)

## Example Maven project

```text
backend/procurement-service/
├── pom.xml
├── mvnw
├── mvnw.cmd
├── .mvn/wrapper/
└── src/
    ├── main/
    │   ├── java/com/procureai/procurement/
    │   │   ├── ProcurementApplication.java
    │   │   ├── request/
    │   │   │   ├── PurchaseRequestController.java
    │   │   │   ├── CreatePurchaseRequest.java
    │   │   │   ├── PurchaseRequestResponse.java
    │   │   │   ├── PurchaseRequestService.java
    │   │   │   ├── PurchaseRequest.java
    │   │   │   ├── PurchaseRequestItem.java
    │   │   │   └── PurchaseRequestRepository.java
    │   │   ├── vendor/
    │   │   ├── order/
    │   │   └── receipt/
    │   └── resources/
    │       ├── application.yml
    │       └── db/migration/V1__initial_procurement.sql
    └── test/java/com/procureai/procurement/request/
        ├── PurchaseRequestServiceTest.java
        └── PurchaseRequestIntegrationTest.java
```

Group classes by feature. Keep the Spring Boot application class above the feature packages so component scanning covers them. Each service owns its dependencies. Exchange API data across services and keep JPA entities private to their owner.

## Trace POST /api/v1/purchase-requests

1. The controller validates the input DTO, including nonempty items and positive quantities and prices. Reject client-supplied identity, status and totals.
2. The service checks employee permissions, derives requester and tenant from verified credentials and computes the sum of quantity times unit price with BigDecimal.
3. Within one transaction, persist the request and its lines through the repository. If any line fails, roll back the request. Return a response DTO with the ID, total and PENDING_APPROVAL after commit.
4. Test that ten laptops at ₹50,000 and ten mice at ₹500 return 201 and ₹5,05,000. Test zero quantity, cross-tenant reads and self-approval separately.

## Invoice matching

For each order line, lock allocation changes by tenant and order line. Check current delivery evidence and subtract other active allocations from the lesser of ordered and received units. Exclude rejected and superseded revisions. Check availability and write allocations in one transaction. Block full approval on shortage.

Compare billed and agreed unit prices before rounding. For an increase, test whether 100 × (billed − agreed) exceeds 5 × agreed. Exactly 5% routes to procurement first. Higher increases require finance review. Record the actor, role, timestamp, reason and status transition with each decision.

## Database lifecycle

The [SQL exercise](Database-Schema.sql) uses psql commands to switch between four pre-existing empty databases. Reserve it for a disposable exercise. It contains no business records.

For the application, provision databases and service credentials through infra. Move each database’s definitions into that service’s Flyway V1 migration, omitting psql commands and script-level transaction wrappers. Ensure pgvector is available in ai_db. Start with empty databases to avoid duplicate objects. The gateway needs no migrations.

After V1 has run, add a new version for each change. For example, invoice-service could add V2__add_due_date.sql containing:

```sql
ALTER TABLE invoices ADD COLUMN due_date DATE;
```

Existing rows retain their data and get a null due date. Map the field as LocalDate. Flyway tracks applied scripts per database. Hibernate validates mappings with spring.jpa.hibernate.ddl-auto=validate. Test fresh installs and upgrades separately. Use database backups to restore records.
