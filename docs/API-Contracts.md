# ProcureAI REST API contracts

Day 2 · Lesson 9 · Proposed v1 design for the [MVP](SRS.md). The local Day 6 gateway exposes GET /auth/health, GET /procurement/health, GET /auth/csrf and POST /auth/register. All other endpoints below are planned.

## Conventions

Use the gateway at `http://127.0.0.1:8080/api/v1` locally and HTTPS in deployment. Paths below are relative to this base. Send JSON except for multipart uploads. Treat IDs as opaque strings. INR amounts use decimal strings with two fractional digits, parsed as BigDecimal. This draft extends the README’s single-product sketch to multiple lines.

## Identity and access

| Method and path | Input | Success |
| --- | --- | --- |
| GET /auth/csrf | Keep the session cookie | 200 with headerName and token |
| POST /auth/register | Same session cookie, X-CSRF-TOKEN header and JSON with organizationName, name, email, password | 201 with organizationId and initial admin userId |
| POST /auth/login | organizationId, email, password | 200 with profile and session cookies |
| POST /auth/refresh | Refresh cookie | 204 with rotated cookies |
| POST /auth/logout | Current session | 204, revoke session and clear cookies |
| GET /users/me | Current session | 200 with userId, organizationId and roles |
| POST /users/invite | Admin supplies email and roles | 201 with invitationId |
| PATCH /users/{id}/roles | Admin supplies roles | 200 with updated roles |

The [local registration lab](../backend/api-gateway/README.md#day-6-registration-lab) accepts nonblank organization and admin names up to 200 characters and a valid email up to 254 characters. Passwords must be nonblank, at least 15 Unicode code points and at most 72 UTF-8 bytes. Missing or mismatched CSRF credentials return 403. Invalid input, including extra fields, returns 400. Each successful submission creates a fresh organization and assigns its first user ADMIN.

Planned login uses the organisation ID to distinguish identical email addresses across tenants. Verify membership before issuing cookies. Access and refresh tokens stay in HttpOnly cookies with SameSite=Lax and Secure over HTTPS. For browser writes, obtain a CSRF token from GET /auth/csrf and send it in X-CSRF-TOKEN. Renew it after session changes. Business services derive actor and tenant from verified credentials. Enforce resource ownership and role checks on every request.

## Create a purchase request

Employee sends POST /purchase-requests with a department, reason and at least one item. Require nonblank text, positive integer quantities and positive prices. Reject client-supplied totals, actor IDs or tenant IDs.

```json
{
  "department": "Engineering",
  "reason": "New starters",
  "items": [
    {"description": "Laptop", "quantity": 10, "unitPrice": "50000.00"},
    {"description": "Mouse", "quantity": 10, "unitPrice": "500.00"}
  ]
}
```

After saving all lines together, return 201 Created with Location /api/v1/purchase-requests/PR-1001.

```json
{"requestId":"PR-1001","totalAmount":"505000.00","status":"PENDING_APPROVAL"}
```

GET /purchase-requests/{id} returns 200 with the request and its line IDs. Employees can read their own requests. Procurement managers can read their organisation’s requests.

## Procurement and finance

| Method and path | Who and input | Success |
| --- | --- | --- |
| POST /vendors | Procurement supplies name and email | 201 with vendorId |
| PATCH /vendors/{id} | Procurement changes status | 200 with vendor status |
| POST /purchase-requests/{id}/decisions | Procurement supplies decision and reason, no self-approval | 201 with decisionId and request status |
| POST /purchase-orders | Procurement supplies approved requestId, active vendorId and lines with requestItemId, quantity and agreedPrice | 201 with orderId and order line IDs |
| POST /goods-receipts | Procurement supplies orderId and lines with orderItemId and quantity | 201 with receiptId. Permit partial delivery |
| POST /invoices | Finance submits multipart file (PDF), orderId, vendorId and invoiceNumber | 202 with invoiceId, revisionId and processing status |
| POST /invoices/{id}/revisions | Finance submits a corrected PDF | 202 with new revisionId under the same invoice |
| GET /invoices/{id} | Assigned reviewer or finance | 200 with current revision, processing state and available match results |
| PATCH /invoices/{id}/revisions/{revisionId} | Finance corrects extracted items before matching | 200 with corrected fields |
| POST /invoices/{id}/revisions/{revisionId}/decisions | Assigned reviewer supplies decision and reason | 201 with decisionId and updated status |

For uploads, acknowledge only after durable storage and scheduling. Return a Location header pointing to the invoice. Poll that URL for progress. Identify duplicate invoices by organisation, vendor and invoice number. Reject stale revisions. Capture actor, role, timestamp, reason and status transition on every decision.

Example GET /invoices/401 after processing ten laptops, all delivered, billed at ₹55,000 against ₹50,000 agreed.

```json
{"invoiceId":"401","invoiceNumber":"INV-101","revisionId":"601","status":"FLAGGED","quantityMatched":true,"priceMatched":false,"expectedAmount":"500000.00","invoiceAmount":"550000.00","discrepancy":"50000.00","reviewerRole":"FINANCE_MANAGER"}
```

For positive increases through 5%, procurement reviews first. Above 5%, finance reviews the exception. Finance holds final approval authority. Decisions use APPROVED or REJECTED and a nonblank reason. Block full approval if billed units exceed the lesser of ordered and received units minus other active allocations. A notification link cannot approve an invoice.

## AI and internal communication

- Admin POST /ai/documents with multipart PDF and title returns 202 with documentId.
- Authenticated POST /ai/chat with question and optional sessionId returns 200 with answer and citations containing documentId, page and passage. Report insufficient evidence explicitly. Filter retrieval by tenant and permission. AI outages leave manual review available.
- Invoice calls Procurement directly via GET /internal/v1/purchase-orders/{id}/matching-details using authenticated service identity and verified tenant context. Return vendorId and lines with orderItemId, orderedQuantity, receivedQuantity and agreedPrice. Keep this route off the public gateway.

## Lists and errors

GET /purchase-requests, /vendors, /purchase-orders and /invoices accept zero-based page, size (default 20, maximum 100) and optional status. Sort by descending internal ID. Apply access filters before pagination and counting.

```json
{"items":[{"requestId":"PR-1001","status":"PENDING_APPROVAL"}],"page":0,"size":20,"totalElements":1}
```

Use 400 for malformed or invalid input, 401 for missing or expired authentication, 403 for insufficient permissions, 404 for missing or out-of-scope records, 409 for duplicates or invalid transitions, 415 for unsupported media and 503 for temporary unavailability.

```json
{"status":400,"code":"VALIDATION_FAILED","errors":[{"field":"items[0].quantity","message":"Quantity must be greater than zero"}]}
```
