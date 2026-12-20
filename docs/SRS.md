# ProcureAI software requirements specification

Day 1 · Version 1.0 · MVP requirements · [Project overview](../README.md)

## Purpose and scope

Help purchasing and finance teams catch billing mistakes before payment. A reviewer must be able to trace an invoice back to the approved order, delivery evidence, applicable policy and final decision.

The first release covers purchase requests through vendor notification. Payment execution, quotation comparison and multi-level approvals are outside this release. The MVP supports INR only. Finance uploads invoices on behalf of vendors. Vendor login and GST calculation are deferred. The examples use INR and exclude taxes, shipping and discounts.

## Functional requirements

| ID | Actor | Required behaviour |
| --- | --- | --- |
| FR-01 | Admin | Register an organisation through self-service as its first admin, invite users, assign roles and maintain policies and contracts. |
| FR-02 | Employee | Submit product, quantity, unit price, department and reason. Receive a request ID, calculated total and pending approval status. Track the decision. |
| FR-03 | Procurement manager | Manage vendors, approve or reject requests, issue a vendor order only for an approved request and record quantities received against it. |
| FR-04 | Finance manager | Upload a vendor invoice, inspect extracted fields against the original and correct unreadable fields before matching. Identify potential duplicates before processing again. |
| FR-05 | System | Compare billed quantity with remaining ordered and received quantities and billed price with the order price. Show each comparison separately and flag mismatches. |
| FR-06 | Reviewer | Ask about a discrepancy and see supporting policy text with document and page references. Show when evidence is missing. |
| FR-07 | Finance manager | Review flagged invoices, approve an exception or reject it and request a correction. Record the actor, timestamp, decision and reason. |
| FR-08 | System | Notify the assigned reviewer of discrepancies, remind reviewers about pending items and notify the vendor of the recorded outcome. |
| FR-09 | Authorised users | View spending, activity and purchase history within their permitted scope. |

## Quality and security requirements

| ID | Guarantee | How to verify |
| --- | --- | --- |
| NFR-01 | Derive organisation and permissions from authenticated membership on every operation. | Try another organisation’s invoice ID and policy search. Neither may expose data. An employee opening a finance link cannot approve. |
| NFR-02 | Calculate financial differences deterministically with Java BigDecimal. | Repeating the same comparison with AI disabled produces identical amounts and flags. |
| NFR-03 | Keep manual review available during AI outages. | Disable the AI service and record a decision with its audit entry. |
| NFR-04 | Process repeated discrepancy events safely. | Deliver the same event twice and verify one review and one initial email. |

## Acceptance examples

For FR-05, assume one order for 10 laptops at ₹50,000 each, all delivered unless stated otherwise. The MVP requires finance approval for price increases **above 5%**.

| Case | Input | Expected result |
| --- | --- | --- |
| Exact match | 10 billed at ₹50,000 | Both checks pass. Difference ₹0. Matching alone grants no payment authority. |
| Price mismatch | 10 billed at ₹55,000 | Quantity passes. Price fails. Flag ₹50,000 excess (10%). Finance manager approval required. |
| Boundary | 10 billed at ₹52,500 | Flag ₹25,000 excess (5%). The above-5% rule does not trigger. Route to the procurement manager for review. |
| Short delivery | 8 received, 10 billed at ₹50,000 | Unit price passes. Flag two units billed beyond receipt even though the invoice total equals the order total. |

For FR-02 and FR-03, submitting the laptop request must return ₹5,00,000 and PENDING_APPROVAL. Attempting to issue an order before approval must leave the order list unchanged.

For FR-06 through FR-08, use INV-101 and the sample policy. Verify the explanation cites Procurement_Policy.pdf, page 7, section 4.2. Test approval and rejection on separate runs. Each run must produce the corresponding audit entry and vendor notification.

## Business rules

| ID | Requirement |
| --- | --- |
| BR-01 | Every user belongs to an organisation. |
| BR-02 | Scope every record, document and AI retrieval to the authenticated organisation and user permissions. |
| BR-03 | Reject purchase requests with missing product, nonpositive quantity or nonpositive unit price. |
| BR-04 | Prevent requesters from approving their own requests, even if they hold multiple roles. |
| BR-05 | Only approved requests can generate purchase orders. |
| BR-06 | Issue orders only to active vendors. |
| BR-07 | Allow partial receipts. Require explicit authorisation to record quantities above the order. |
| BR-08 | Detect duplicates by organisation, vendor and invoice number. Keep corrected versions linked to the original and count each liability once. |
| BR-09 | Flag price or quantity mismatches. Apply the routing and quantity checks below independently. |
| BR-10 | Audit every approval and rejection with record ID, actor, role, timestamp, previous and new status, and reason. |
| BR-11 | Only authorised humans can approve. AI explains evidence and n8n delivers notifications. A review link confers no authority. |
| BR-12 | Use Java BigDecimal for money. Compare the unrounded increase with the threshold before formatting percentages for display. |

## Matching and review

Compare each billed line with its agreed unit price. For partial invoices, use the quantity billed on that line to calculate the expected amount.

| Unit price increase | Required action |
| --- | --- |
| Zero | Price passes. Mark the invoice matched only if quantity and duplicate checks also pass. |
| Greater than zero through 5% inclusive | Flag for procurement manager review. Finance retains final invoice approval authority. |
| Above 5% | Flag for finance manager approval or rejection of the exception. |

One order can have multiple receipts and invoices. For each line, subtract units already allocated to other active invoices from the lesser of ordered and received units. Exclude rejected and superseded versions. Prevent simultaneous submissions from claiming the same units. If billed units exceed the balance, block full approval until the discrepancy is resolved, regardless of price review.

## Additional acceptance checks

| Scenario | Expected result |
| --- | --- |
| ₹1,00,000 order billed at ₹1,03,000, quantities agree | 3% increase goes to procurement. |
| ₹1,00,000 order billed at ₹1,05,001, quantities agree | 5.001% increase goes to finance even if displayed as 5.00%. |
| 100 keyboards ordered at ₹1,000, 80 received, 100 billed | Block full approval. Show 20 unverified units worth ₹20,000. |
| 100 ordered, successive deliveries and matching invoices of 40, 30 and 30 | Remaining order balances are 60, 30 and 0. Flag any further billing. |
| Same invoice submitted twice | Prevent a second liability. Another vendor may use the same invoice number. |
| Requester attempts self-approval or manager selects an inactive vendor | Reject the operation and preserve the previous state. |
