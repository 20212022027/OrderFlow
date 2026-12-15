
# OrderFlow REST API Documentation

## 1. General Information

| Property | Value |
|---|---|
| API Name | OrderFlow REST API |
| Base URL | http://localhost:8080 |
| Protocol | HTTP |
| Data Format | JSON |
| Authentication | JWT Bearer Token |
| Database | PostgreSQL |
| Currency | USD |

The OrderFlow API provides authentication, product management, order management, payment registration, courier wallets, withdrawal management, and notifications.

All financial amounts are represented as integer values in cents.

For example:

- 100 = 1.00 USD
- 1050 = 10.50 USD
- 15000 = 150.00 USD

Resource identifiers use UUID values.

Date and time values use ISO 8601 format.

## 2. Authentication and Authorization

The API supports two user roles:

| Role | Description |
|---|---|
| MANAGER | Manages products, orders, couriers, payments, and withdrawals |
| COURIER | Manages assigned deliveries, payments, earnings, and withdrawals |

Protected endpoints require the following HTTP header:

```http
Authorization: Bearer YOUR_ACCESS_TOKEN
```

JSON requests require:

```http
Content-Type: application/json
```

Access tokens are valid for 3600 seconds (one hour).

Users with temporary passwords must change their passwords before accessing protected business operations.

Role-based authorization and resource ownership restrictions are enforced by the backend.

## 3. System Endpoints

These endpoints do not require JWT authentication.

| Method | Endpoint | Description |
|---|---|---|
| GET | / | Root endpoint |
| GET | /health | Application liveness |
| GET | /ready | Database readiness |
| GET | /metrics | Prometheus application metrics |

### 3.1 Health Check

GET /health

Successful response — HTTP 200:

```json
{
  "status": "UP"
}
```

### 3.2 Readiness Check

GET /ready

Successful response — HTTP 200:

```json
{
  "status": "UP",
  "database": "UP"
}
```

Database unavailable — HTTP 503:

```json
{
  "status": "DOWN",
  "database": "DOWN"
}
```

The health endpoint checks application liveness, while the readiness endpoint verifies database connectivity.

### 3.3 Application Metrics

GET /metrics

Returns application metrics in Prometheus-compatible text format.

## 4. Authentication Endpoints

| Method | Endpoint | Description |
|---|---|---|
| POST | /auth/login | Authenticate a user |
| GET | /auth/me | Retrieve authenticated user information |
| POST | /auth/change-password | Replace a temporary password |

### 4.1 Login

POST /auth/login

Example request:

```json
{
  "accessCode": "EXAMPLE_ACCESS_CODE",
  "password": "EXAMPLE_PASSWORD"
}
```

Example successful response:

```json
{
  "userId": "11111111-1111-4111-8111-111111111111",
  "role": "COURIER",
  "mustChangePassword": false,
  "accessToken": "EXAMPLE_JWT_TOKEN",
  "expiresIn": 3600
}
```

Invalid credentials or inactive accounts are rejected.

### 4.2 Current User

GET /auth/me

Requires a valid JWT.

Returns the authenticated user's identifier, role, and password-change requirement.

### 4.3 Change Temporary Password

POST /auth/change-password

Allows an authenticated user to replace a temporary password.

Tokens containing the previous password-change state become invalid after a successful password change.

## 5. Manager — Courier Management

Required role: MANAGER.

| Method | Endpoint | Description |
|---|---|---|
| GET | /manager/couriers | List all courier accounts |
| GET | /manager/couriers/{id} | Retrieve courier details |
| POST | /manager/couriers | Create a courier account |

Creating a courier account also initializes the courier's wallet.

The backend generates an access code and temporary password for the new courier.

Temporary credentials must be handled securely.

### Courier List and Details

Both GET endpoints require the MANAGER role.

The courier list includes active and inactive courier accounts,
sorted by first name, last name and ID.

Responses contain:

- id
- firstName
- lastName
- phoneNumber
- accessCode
- role
- isActive
- mustChangePassword
- profileImageUrl

Passwords and password hashes are never included in GET responses.

Successful GET responses use Cache-Control: no-store.

An invalid courier ID returns 400 Bad Request.
An unknown ID or an ID belonging to a manager returns 404 Not Found.
Unauthenticated requests return 401 Unauthorized.
Courier accounts receive 403 Forbidden.

## 6. Manager — Product Management

Required role: MANAGER.

| Method | Endpoint | Description |
|---|---|---|
| GET | /manager/products | List products |
| POST | /manager/products | Create a product |
| GET | /manager/products/{id} | Retrieve product details |
| PUT | /manager/products/{id} | Update a product |
| PATCH | /manager/products/{id}/archive | Archive a product |
| PATCH | /manager/products/{id}/restore | Restore an archived product |

### 6.1 Product Model

Example product representation:

```json
{
  "id": "22222222-2222-4222-8222-222222222222",
  "name": "Dishwashing Gel",
  "article": "PRD-001",
  "category": "Cleaning Products",
  "description": "Dishwashing gel, 1 liter",
  "price": 1050,
  "imageUrl": null,
  "isActive": true
}
```

Product articles must be unique.

Archived products are preserved in the database to maintain historical order information.

The product list supports the includeArchived query parameter.

## 7. Manager — Order Management

Required role: MANAGER.

| Method | Endpoint | Description |
|---|---|---|
| GET | /manager/orders | List manager orders |
| POST | /manager/orders | Create an order |
| GET | /manager/orders/{id} | Retrieve order details |
| PATCH | /manager/orders/{id}/cancel | Cancel an eligible order |

### 7.1 Create Order

POST /manager/orders

Example request:

```json
{
  "customerName": "Example Customer",
  "customerPhone": "+10000000000",
  "deliveryAddress": "Example Delivery Address",
  "items": [
    {
      "productId": "22222222-2222-4222-8222-222222222222",
      "quantity": 2
    }
  ],
  "courierReward": 200,
  "notes": "Example delivery instructions",
  "scheduledDeliveryAt": null
}
```

The backend:

- Validates order information.
- Verifies that products are active.
- Copies product names and prices into order items.
- Calculates the total order amount.
- Generates a unique order number.
- Creates the order with AVAILABLE status.
- Notifies eligible couriers.

### 7.2 Order Filtering

Example:

```http
GET /manager/orders?status=DELIVERED&limit=20&offset=0
```

The manager can access orders within the manager's permitted resource scope.

## 8. Courier — Order Management

Required role: COURIER.

| Method | Endpoint | Description |
|---|---|---|
| GET | /courier/orders/available | List available orders |
| GET | /courier/orders | List courier orders |
| GET | /courier/orders/{id} | Retrieve assigned order details |
| PATCH | /courier/orders/{id}/accept | Accept an available order |
| PATCH | /courier/orders/{id}/release | Release an accepted order |
| PATCH | /courier/orders/{id}/start | Start delivery |
| PATCH | /courier/orders/{id}/complete | Complete delivery |

Available order listings do not expose customer contact information or delivery addresses before the order is assigned.

Couriers can access detailed information only for orders assigned to them.

### 8.1 Order Lifecycle

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> ACCEPTED: Courier accepts
    ACCEPTED --> AVAILABLE: Courier releases
    ACCEPTED --> ON_THE_WAY: Courier starts
    ON_THE_WAY --> DELIVERED: Courier completes
    AVAILABLE --> CANCELLED: Manager cancels
    ACCEPTED --> CANCELLED: Manager cancels
```

Cancellation is subject to backend validation, including payment restrictions.

### 8.2 Order Statuses

| Status | Description |
|---|---|
| AVAILABLE | Waiting for a courier |
| ACCEPTED | Assigned to a courier |
| ON_THE_WAY | Delivery in progress |
| DELIVERED | Delivery completed |
| CANCELLED | Order cancelled |

Completing an eligible delivery credits the courier's reward to the courier's wallet.

The backend prevents duplicate earnings for the same order.

## 9. Payment Management

Payments can be registered by authorized managers and couriers.

### 9.1 Manager Payment Endpoints

| Method | Endpoint | Description |
|---|---|---|
| POST | /manager/orders/{id}/payments | Register a payment |
| GET | /manager/orders/{id}/payments | View payments |
| GET | /manager/orders/{id}/payment-summary | View payment summary |

### 9.2 Courier Payment Endpoints

| Method | Endpoint | Description |
|---|---|---|
| POST | /courier/orders/{id}/payments | Register a payment |
| GET | /courier/orders/{id}/payments | View payments |
| GET | /courier/orders/{id}/payment-summary | View payment summary |

### 9.3 Register Payment

Example request:

```json
{
  "amount": 1000,
  "method": "CASH"
}
```

Supported payment methods:

| Method | Description |
|---|---|
| CASH | Cash payment |
| CARD | Card payment |

Payments must have positive amounts.

Partial payments are supported.

The backend prevents payment amounts from exceeding the remaining order balance.

### 9.4 Payment Summary

Example response:

```json
{
  "totalAmount": 2100,
  "paidAmount": 1000,
  "remainingAmount": 1100,
  "cashPaid": 1000,
  "cardPaid": 0,
  "paymentStatus": "PARTIALLY_PAID"
}
```

Payment registration records a payment in OrderFlow. It does not automatically verify external bank transactions or transfer funds.

## 10. Courier Wallet

Required role: COURIER.

| Method | Endpoint | Description |
|---|---|---|
| GET | /courier/wallet | Retrieve wallet information |
| GET | /courier/wallet/transactions | Retrieve transaction history |

### 10.1 Wallet Information

Important wallet fields:

| Field | Description |
|---|---|
| totalEarnings | Total credited earnings |
| totalWithdrawn | Completed withdrawals |
| reservedBalance | Funds reserved for active withdrawal requests |
| balance | Earnings minus completed withdrawals |
| availableBalance | Balance minus reserved funds |
| currency | USD |

Example calculation:

```text
Total earnings:     150.00 USD
Total withdrawn:     50.00 USD
Balance:            100.00 USD
Reserved balance:   30.00 USD
Available balance:  70.00 USD
```

### 10.2 Transaction Types

| Type | Description |
|---|---|
| EARNING | Delivery reward credited |
| WITHDRAWAL | Completed withdrawal |

Example transaction query:

```http
GET /courier/wallet/transactions?type=EARNING&limit=20&offset=0
```

## 11. Courier — Withdrawal Management

Required role: COURIER.

| Method | Endpoint | Description |
|---|---|---|
| POST | /courier/wallet/withdrawals | Create withdrawal request |
| GET | /courier/wallet/withdrawals | List withdrawal requests |
| GET | /courier/wallet/withdrawals/{id} | Retrieve withdrawal details |
| PATCH | /courier/wallet/withdrawals/{id}/request-reschedule | Request meeting rescheduling |
| PATCH | /courier/wallet/withdrawals/{id}/confirm | Confirm receipt of funds |
| PATCH | /courier/wallet/withdrawals/{id}/cancel | Cancel an eligible request |

### 11.1 Create Withdrawal Request

Cash withdrawal example:

```json
{
  "amount": 5000,
  "method": "CASH"
}
```

Bank transfer withdrawal example:

```json
{
  "amount": 5000,
  "method": "BANK_TRANSFER",
  "transferDetails": "EXAMPLE_TRANSFER_DETAILS"
}
```

Supported withdrawal methods:

- CASH
- BANK_TRANSFER

The requested amount must not exceed the available wallet balance.

When a withdrawal request is created, its amount is reserved in the courier's wallet.

## 12. Manager — Withdrawal Management

Required role: MANAGER.

| Method | Endpoint | Description |
|---|---|---|
| GET | /manager/wallets | List courier wallets |
| GET | /manager/withdrawals | List withdrawal requests |
| GET | /manager/withdrawals/{id} | Retrieve withdrawal details |
| PATCH | /manager/withdrawals/{id}/schedule | Schedule cash withdrawal |
| PATCH | /manager/withdrawals/{id}/reschedule | Reschedule cash withdrawal |
| PATCH | /manager/withdrawals/{id}/start-cash-payment | Start cash payment |
| PATCH | /manager/withdrawals/{id}/process | Start bank withdrawal processing |
| PATCH | /manager/withdrawals/{id}/confirm | Confirm payment |
| PATCH | /manager/withdrawals/{id}/reject | Reject an eligible withdrawal |

### 12.1 Schedule Cash Withdrawal

Example request:

```json
{
  "scheduledAt": "2030-01-15T14:00:00+03:00",
  "meetingLocation": "Example Company Office",
  "managerNote": "Bring identification"
}
```

The scheduled date must be in the future.

### 12.2 Withdrawal Statuses

| Status | Description |
|---|---|
| PENDING | Waiting for manager action |
| SCHEDULED | Cash meeting scheduled |
| RESCHEDULE_REQUESTED | Courier requested a different meeting time |
| RESCHEDULED | Cash meeting rescheduled |
| PROCESSING | Payment processing started |
| AWAITING_CONFIRMATION | Manager confirmed payment |
| COMPLETED | Both parties confirmed payment |
| REJECTED | Manager rejected request |
| CANCELLED | Courier cancelled request |

### 12.3 Cash Withdrawal Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> SCHEDULED
    SCHEDULED --> RESCHEDULE_REQUESTED
    SCHEDULED --> RESCHEDULED
    RESCHEDULE_REQUESTED --> RESCHEDULED
    RESCHEDULED --> RESCHEDULE_REQUESTED
    SCHEDULED --> PROCESSING
    RESCHEDULED --> PROCESSING
    PROCESSING --> AWAITING_CONFIRMATION
    AWAITING_CONFIRMATION --> COMPLETED
```

### 12.4 Bank Withdrawal Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> PROCESSING
    PROCESSING --> AWAITING_CONFIRMATION
    AWAITING_CONFIRMATION --> COMPLETED
```

These diagrams show the main successful workflows.

Eligible withdrawal requests can also be rejected or cancelled before payment processing begins.

When a withdrawal is completed, the backend updates the reserved balance, total withdrawn amount, transaction history, and withdrawal status within a database transaction.

The current system records and confirms payments manually. It does not initiate real bank transfers.

## 13. Notifications

Available to authenticated managers and couriers with access to business operations.

| Method | Endpoint | Description |
|---|---|---|
| GET | /notifications | List user notifications |
| GET | /notifications/unread-count | Retrieve unread count |
| PATCH | /notifications/{id}/read | Mark one notification as read |
| PATCH | /notifications/read-all | Mark all notifications as read |

Example:

```http
GET /notifications?unreadOnly=true&limit=20&offset=0
```

Notifications include events related to:

- New orders
- Accepted orders
- Released orders
- Completed deliveries
- Cancelled orders
- Registered payments
- Courier earnings
- Withdrawal requests
- Withdrawal scheduling
- Withdrawal confirmation
- Rejected or cancelled withdrawals

Users can access only their own notifications.

Notifications are stored in the database. External push notification delivery is not implemented.

## 14. Pagination

Supported list endpoints use limit and offset parameters.

Example:

```http
GET /courier/orders?limit=20&offset=0
```

| Parameter | Description |
|---|---|
| limit | Maximum number of returned records |
| offset | Number of records to skip |

For endpoints using the standard pagination configuration:

- Default limit: 50
- Minimum limit: 1
- Maximum limit: 100
- Default offset: 0

Supported filters depend on the endpoint.

## 15. HTTP Status Codes

The API uses standard HTTP response status codes.

| Status | Meaning |
|---|---|
| 200 OK | Successful request |
| 201 Created | Resource successfully created |
| 400 Bad Request | Invalid request or input |
| 401 Unauthorized | Invalid or missing authentication |
| 403 Forbidden | Insufficient permissions |
| 404 Not Found | Resource unavailable |
| 409 Conflict | Duplicate resource or invalid state transition |
| 500 Internal Server Error | Unexpected backend error |
| 503 Service Unavailable | Required backend service unavailable |

The exact response status depends on the endpoint and validation result.

An example error response:

```json
{
  "message": "Invalid request"
}
```

Unexpected server errors must not expose sensitive implementation details.

## 16. Security

The API implements:

- JWT authentication.
- Role-based authorization.
- Resource ownership validation.
- PBKDF2 password hashing.
- Temporary password replacement.
- Input validation.
- Database transaction management.
- Environment-based secret configuration.
- Structured application logging.

Passwords, access tokens, personal information, and bank transfer details must not be included in application logs.

The current local deployment uses HTTP. HTTPS and additional security hardening are required for production deployment.

## 17. Testing

The backend contains 17 automated tests:

| Category | Number |
|---|---:|
| Unit and backend tests | 10 |
| PostgreSQL integration tests | 7 |

The integration tests cover:

- Authentication
- Product management
- Order management
- Payment management
- Wallet operations
- Notifications
- Courier order management

GitHub Actions executes the tests automatically before Docker image creation.

## 18. Monitoring and Logging

Application metrics are available at:

http://localhost:8080/metrics

Prometheus:

http://localhost:9090

Grafana Monitoring Dashboard:

http://localhost:3000/d/orderflow-monitoring

Grafana Logging Dashboard:

http://localhost:3000/d/orderflow-logging

Example PromQL query:

```promql
up{job="orderflow-backend"}
```

Example LogQL query:

```logql
{job="orderflow-backend"} | json | __error__="" | level="ERROR"
```

## 19. API Integration Example

PowerShell health check:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/health"
```

PowerShell authenticated request:

```powershell
$headers = @{
    Authorization = "Bearer YOUR_ACCESS_TOKEN"
}

Invoke-RestMethod `
    -Uri "http://localhost:8080/auth/me" `
    -Headers $headers
```

Replace YOUR_ACCESS_TOKEN with a valid token obtained through the login endpoint.

## 20. Current Limitations

- Android-to-backend integration is pending.
- External payment gateway integration is not implemented.
- Bank transfers require manual processing.
- External push notifications are not implemented.
- Production HTTPS configuration is pending.
- Remote production deployment is not configured.

This document describes the current OrderFlow backend implementation and provides illustrative API examples.

It is not a complete machine-readable OpenAPI specification.

For exact request validation and response schemas, refer to the backend route and data model definitions.

## Courier account management extensions (Batch 01)

Manager-only routes, using an active manager JWT after password change:

| Method | Path | Body |
|---|---|---|
| POST | `/manager/couriers` | Existing fields; optional `accessCode`, `password`, `reason` |
| PATCH | `/manager/couriers/{id}` | `firstName`, `lastName`, `phoneNumber`, `accessCode`; optional `reason` |
| POST | `/manager/couriers/{id}/reset-password` | Optional `password`, `reason`; `{}` generates a password |
| POST | `/manager/couriers/{id}/suspend` | `{"reason":"..."}` |
| POST | `/manager/couriers/{id}/unsuspend` | `{}` or optional `reason` |
| POST | `/manager/couriers/{id}/archive` | `{"reason":"..."}` |
| POST | `/manager/couriers/{id}/restore` | `{}` or optional `reason` |
| GET | `/manager/couriers/{id}/activity?limit=50&offset=0` | None |
| PUT | `/manager/couriers/{id}/photo` | Raw JPEG or PNG bytes (not multipart), 2 MiB max |
| DELETE | `/manager/couriers/{id}/photo` | None |

Lifecycle and photo updates return `{"accountStatus":"ACTIVE","changed":true}` (status may also be SUSPENDED or ARCHIVED). Repeated state requests that already match the target are no-ops. Suspend and archive require a reason of 1–500 characters; other reasons are optional, maximum 500. Do not include credentials, banking information or other secrets in free-text reasons. Invalid input returns 400, unauthenticated 401, forbidden 403, missing courier 404, state/financial conflicts 409. Invalid photo type returns 415; oversize body 413. Archived accounts cannot be edited, reset or have photos changed until restored. Restore activates the same account; it does not reset its password or wallet. Archiving is blocked by accepted/in-progress orders, pending withdrawal requests, missing wallet or any outstanding/reserved balance. Suspended couriers must be unsuspended to finish courier-only actions; no orders or withdrawals are automatically cancelled.

Courier list/detail retain the existing fields and add `accountStatus`, `createdAt`, `lastLoginAt` (nullable), and `archivedAt` (nullable). Last login records successful credential verification, including temporary-password sign-in; rejected logins do not update it. Historical activity begins with V013 and contains manager ID, action, changed field names or status transition, optional reason and timestamp, not password/hash/access-code values or photo bytes. No activity is invented for older actions. All manager mutations and audit inserts are atomic. Activity is paginated (limit 1–100, default 50; offset >= 0).

`GET /couriers/{id}/photo` returns normalized PNG bytes only to an authenticated manager or the same courier (after required password change). `profileImageUrl` is a relative authenticated endpoint for newly uploaded photos. The client must resolve the path against its API base URL and send a bearer token; do not treat the endpoint as a public image link. JPEG/PNG input dimensions are limited to 2048 pixels per side, normalized to <=512 pixels per side, metadata removed. Storage is PostgreSQL BYTEA, included in database backups.

Order responses include `courierFirstName` and `courierLastName` snapshots when assigned. At V014, existing assigned rows are backfilled with the current names; their actual names at acceptance cannot be reconstructed. New assignments capture the name at acceptance. Release clears current assignment snapshots, re-acceptance creates new snapshots; delivery and cancellation preserve them. Order/withdrawal creation and courier order actions lock the account row and recheck session version in the transaction. Other requests already executing at the time of revocation are not automatically cancelled.

JWTs without `auth_version` must be replaced by a new login after deployment. Successful password changes/resets, access-code changes and account lifecycle changes increment the version; prior JWTs cannot become valid again. No new cash settlement API is introduced.


## Delivery method and payment resolution (V016)

- `POST /manager/orders`: optional `deliveryMethod` is `COURIER_DELIVERY` (default) or `SELF_PICKUP`. Self pickup requires zero courier reward; it is excluded from courier available orders and cannot be accepted by a courier. A prepaid delivery remains deliverable. New order numbers use a database sequence (`ORD-000001`); old numbers and UUIDs remain unchanged.
- `POST /manager/orders/{id}/payments` and `POST /courier/orders/{id}/payments`: optional `allowOverpayment` (default false). With explicit true, the final payment may exceed the remaining balance. Once financially settled, additional payments are rejected. `OVERPAID` has zero remaining amount; excess is not sales revenue or courier earnings. No automatic refund, change or tip is performed.
- Payment summary additionally provides `overpaidAmount`, `approvedShortfall`, `paymentIssueStatus`, `paymentIssueReason`, `paymentDecisionReason`. All monetary values are integer cents. The invariant is `paidAmount - overpaidAmount + approvedShortfall + remainingAmount = totalAmount`. Cash and card sums still equal money received. `SHORT_PAYMENT_ACCEPTED` means the manager approved the shortfall, not that the missing money was received.
- `POST /courier/orders/{id}/payment-issue`: `{ "action": "OPEN", "reason": "..." }` for assigned ON_THE_WAY/DELIVERED orders with debt. Sends an in-app notification to the owning manager.
- `POST /manager/orders/{id}/payment-issue`: `{ "action": "ACCEPTED" | "REQUIRE_FULL" | "REJECTED" | "PICKUP", "reason": "..." }`. An active issue can be reviewed again until financially settled. `ACCEPTED` records the outstanding amount as an approved shortfall, preserves actual payments and fixed reward. `REQUIRE_FULL` and `REJECTED` keep the debt and block further delivery completion while unpaid. Neither reverses a delivery already physically completed; `REJECTED` is not allowed for already delivered orders. Full payment resolves an open issue. `PICKUP` is manager-only for a financially settled self-pickup order still AVAILABLE and marks the physical handover DELIVERED without courier earnings.
- Order locks serialize payment registration, issue decisions and delivery completion. Issue event history is stored in `order_payment_issue_events`. In-app notifications use existing authenticated notification endpoints; no background push service is introduced.
- Previously existing orders default to courier delivery. No historic financial amounts or original order identifiers are rewritten.

## Batch 05: Own profile and notification refresh

- `GET /auth/profile`: returns only the authenticated account's ID, role, names, phone, access code, creation timestamp, last successful login and `hasPhoto`. No password, password hash or token is returned. A temporary-password session cannot access it.
- `GET /auth/profile/photo`: authenticated own-profile PNG, or 404 when absent. No public URL or shared cache. Managers can use `PUT` (JPEG or PNG, max 2 MiB, normalized with metadata removed) and `DELETE` on the same path to change **their own** image. Courier photos remain controlled by the manager through the existing courier-management endpoints. V017 adds a separate manager photo table; V001–V016 are unchanged.
- `POST /auth/profile/change-password`: active manager or courier after any required password change; same request and password policy as `/auth/change-password`, but for voluntary changes. Requires current password; increments `auth_version` atomically, revokes all previous JWTs, requires sign-in again. The existing temporary-password endpoint retains its original behavior. No passwords are persisted or shown in profile.
- Android polls `GET /notifications/unread-count` in the foreground approximately every 15 seconds; first notification page refreshes in foreground, older pages manually. Badge capped at 99+. Successful mark-read operations request an immediate badge update. Existing order links use authenticated order details for both roles. No background push delivery.


## Batch 06 — Customers and Manager Reports

All new endpoints require an active MANAGER session without mandatory password change. Customers and order analytics are scoped to the authenticated manager; wallet and withdrawal history follows existing shared manager visibility.

- `GET /manager/customers?q=&state=ACTIVE|ARCHIVED|ALL&offset=0` returns 50 rows. `POST /manager/customers` creates `{fullName,phone,address,notes}`. `PATCH /manager/customers/{id}` edits active records. `PATCH /manager/customers/{id}/status` takes `{active:true|false}`. Duplicate trimmed name (case insensitive) and exact trimmed phone per manager is rejected, including archived records.
- `GET /manager/customers/{id}/history?offset=0` returns count, financial totals and paginated historical orders. Cancelled orders count in history but not financial sums.
- `POST /manager/orders` accepts optional `customerId`. Active ownership is checked inside order transaction; existing snapshots are preserved. Existing orders remain unlinked.
- `GET /manager/financial-history?from=<ISO offset datetime>&to=<exclusive ISO offset datetime>&type=ALL&courierId=<optional UUID>&offset=0` reads existing payment, earning, withdrawal history and payment resolution records; no second ledger. Historical earning actor not stored, shown as unknown; withdrawal bank details and free-form reasons excluded. Historical gaps are not invented.
- `GET /manager/analytics?from=...&to=...` returns order status counts, current payment totals for order creation date cohort, outstanding net of approved shortfall, reward, expected share, overpayments, delivered product rankings, UTC daily trends, courier cohort completions and all-time current wallet balances. Not cash-flow-by-payment-date or net profit. Monetary fields are USD cents.
- V018 customers_and_reporting is a new migration on the restored V017 line. Never use the archived experimental offline V018 DB with these sources. Offline work remains deferred.
