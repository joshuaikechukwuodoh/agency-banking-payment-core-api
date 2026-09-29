# Agency Banking & Payment Core API

A Spring Boot portfolio backend that models an agency banking and payment core system. It includes customer onboarding, agents, accounts, wallets, deposits, withdrawals, transfers, double-entry ledger accounting, POS terminal management, ISO 8583-style switching concepts, reversals, reconciliation, external payment simulation, webhook processing, settlement tracking, Swagger documentation, and an isolated Apache Fineract integration layer.

This project is designed to be inspected by recruiters, fintech engineers, interviewers, and backend developers who want to see practical API design, transaction safety, accounting rules, security controls, and integration-ready architecture in one coherent codebase.

## Portfolio Honesty Statement

This is a hands-on portfolio project.

It simulates payment-switch behavior and demonstrates integration-ready architecture for ISO 8583 and core banking systems. It does not claim live production integration with Nigerian payment switches, NIBSS, NIP, Interswitch, Unified Payments, card networks, or production banking infrastructure.

The Apache Fineract module is a clean development/sandbox integration layer for learning and demonstration. It does not claim professional production Fineract operations experience.

No real card data, PIN, PIN block, CVV, Track 2 data, or production payment credentials are handled by this project.

## Tech Stack

- Java 21
- Spring Boot 3.5.x
- Maven
- Spring Security
- JWT authentication
- PostgreSQL / Neon-ready configuration
- Spring Data JPA / Hibernate
- Flyway database migrations
- OpenAPI / Swagger UI
- JUnit, Mockito, Spring Boot Test
- Apache Fineract integration layer
- ISO 8583 simulator architecture

## Why This Project Exists

Agency banking systems sit at the intersection of identity, accounts, agent networks, POS devices, transaction processing, ledger accounting, switching, reversals, reconciliation, settlement, and external core banking integrations.

This project exists to demonstrate those backend concepts in a portfolio-safe way:

- realistic domain boundaries
- clear service orchestration
- idempotent financial operations
- double-entry ledger discipline
- secure role-based APIs
- testable provider abstractions
- no fake claims of production switch access

## Main Features

- User registration and JWT login
- Role support for `CUSTOMER`, `AGENT`, and `ADMIN`
- Customer profile creation
- Agent profile creation
- Account creation
- Wallet creation and balance checks
- Deposits
- Withdrawals
- Transfers
- Transaction history
- Double-entry ledger records
- Audit logs
- POS terminal creation, lookup, and blocking
- ISO 8583-style request/response concepts
- `PaymentSwitch` abstraction
- Switch simulator with approved, insufficient-funds, unavailable, and system-error scenarios
- Reversal processing with compensating ledger entries
- Reconciliation between internal transactions and external switch/provider records
- Payment initiation and verification
- Webhook processing with duplicate-event protection
- Settlement batch and entry calculation
- Apache Fineract client and adapter services
- Swagger/OpenAPI documentation
- Unit, integration, security, and financial consistency tests

## Architecture

The application follows a conventional layered Spring Boot architecture.

```text
Client / POS / Swagger UI
    |
    v
REST Controllers
    |
    v
Services
    |
    +--> Auth
    +--> Customer
    +--> Agent
    +--> Account
    +--> Wallet
    +--> Transaction
    +--> Ledger
    +--> Audit
    +--> Reversal
    +--> Reconciliation
    +--> Payment
    +--> Webhook
    +--> Settlement
    |
    v
Repositories
    |
    v
PostgreSQL / Neon
```

POS and switch simulation are kept behind abstractions:

```text
POS
  |
  v
POS Service
  |
  v
ISO 8583 Service
  |
  v
PaymentSwitch
  |
  v
SwitchSimulator
```

Fineract integration is isolated from the local business domain:

```text
Spring Boot Domain
    |
    v
Fineract Integration Layer
    |
    v
Apache Fineract
```

The local Spring Boot domain remains the main business system for this portfolio API. Fineract is treated as an external core banking integration target, not as a silent replacement for local wallet or ledger logic.

## Package Structure

```text
src/main/java/com/portfolio/agencybanking/
  account/              Account entities, DTOs, repository, service, controller
  agent/                Agent profile and POS ownership logic
  audit/                Audit log entity and audit service
  auth/                 Registration, login, JWT response DTOs
  common/               Shared config, security, API response, exceptions
  customer/             Customer profile logic
  integration/fineract/ Apache Fineract client, config, DTOs, adapter services
  iso8583/              ISO 8583-style messages, mapping, request builder
  ledger/               Double-entry ledger entries and posting service
  payment/              Payment initiation, verification, provider simulator
  pos/                  POS terminal management
  reconciliation/       Internal vs external record comparison
  reversal/             Transaction reversal workflow
  settlement/           Settlement batches and entries
  switching/            PaymentSwitch abstraction and simulator
  transaction/          Deposits, withdrawals, transfers, transaction history
  user/                 User entity, roles, status, repository
  wallet/               Wallet balances and balance APIs
  webhook/              Provider callback processing
```

Integration tests live under:

```text
src/test/java/com/portfolio/agencybanking/integration/
```

This test package is separate from the production `integration/fineract` package.

## Database Design Summary

Flyway migrations create and evolve the schema. Important tables include:

- `users`
- `customers`
- `agents`
- `accounts`
- `wallets`
- `transactions`
- `ledger_entries`
- `audit_logs`
- `pos_terminals`
- `reversal_requests`
- `reconciliation_runs`
- `reconciliation_entries`
- `payment_requests`
- `webhook_events`
- `settlement_batches`
- `settlement_entries`

The schema uses primary keys, foreign keys, unique constraints, indexes, enum-like `CHECK` constraints, positive amount checks, non-negative wallet balance checks, and optimistic wallet versioning. Financial records use `NUMERIC(19, 2)` in the database and `BigDecimal` in Java.

## Authentication Flow

1. A user registers through `POST /api/auth/register`.
2. Passwords are hashed with BCrypt.
3. A user logs in through `POST /api/auth/login`.
4. The API returns a JWT.
5. Protected endpoints require `Authorization: Bearer <token>`.
6. Spring Security validates the token and enforces route-level role checks.

Public endpoints are intentionally limited to authentication, Swagger/OpenAPI, health check, and the simulator webhook endpoint.

## Customer Flow

A customer user can:

1. Register and log in.
2. Create a customer profile.
3. Create an account.
4. Create or retrieve the account wallet according to the current API flow.
5. Deposit, withdraw, transfer, and view transaction history.
6. Check wallet balance.

Customer-owned APIs are guarded so users cannot read or mutate another customer's sensitive resources by guessing IDs or references.

## Agent and POS Flow

An agent user can:

1. Register and log in.
2. Create an agent profile.
3. Register a POS terminal.
4. View assigned POS terminals.
5. Validate active terminals.

Blocked terminals cannot be used by the POS validation flow. Admin endpoints can inspect and manage POS records where supported.

## Accounts and Wallets

`Account` represents a customer bank account record.

`Wallet` represents the internal balance container attached to an account. It tracks:

- available balance
- ledger balance
- optimistic version

Financial updates use `BigDecimal` and transactional service methods. Wallet mutation paths use database write locking to protect against concurrent double-spend scenarios.

## Transaction Flow

The transaction module supports:

- deposits
- withdrawals
- transfers
- transaction lookup
- transaction history

A successful money movement generally follows this pattern:

```text
Validate authenticated user
Validate amount and currency
Load account and wallet
Create PENDING transaction
Move wallet balance
Post balanced ledger entries
Mark transaction SUCCESSFUL
Write audit log
Return safe response
```

If a financial step fails, the transactional boundary rolls back the operation so partial wallet or ledger state is not left behind.

## Double-Entry Ledger

Every successful financial movement creates balanced debit and credit entries.

Examples:

- Deposit: debit the customer account and credit the clearing account.
- Withdrawal: credit the customer account and debit the clearing account.
- Transfer: debit the source account and credit the destination account.
- Reversal: append compensating entries instead of deleting original entries.

For each successful financial event:

```text
total debit == total credit
```

Ledger entries are treated as append-only accounting records. Reversal logic does not delete or rewrite the original ledger entries.

## Idempotency

Idempotency prevents duplicate financial effects from repeated requests.

The project uses separate idempotency concepts:

- transaction idempotency key: prevents duplicate deposit, withdrawal, or transfer effects
- payment idempotency key: prevents duplicate external payment initiation
- webhook unique event key: prevents duplicate callback processing
- reversal original transaction uniqueness: prevents duplicate reversals from moving money twice
- settlement transaction uniqueness: prevents settling the same transaction twice

This matters because real financial systems must handle retries, network timeouts, client resubmissions, and duplicate provider callbacks.

## POS and ISO 8583 Concepts

The ISO 8583 module models payment-message concepts such as:

- MTI
- processing code
- amount
- STAN
- RRN
- terminal ID
- merchant ID
- currency code
- response code mapping

This is a simplified educational model. It is not a certified ISO 8583 implementation and does not handle sensitive cardholder data.

## Switch Simulator

The switch simulator sits behind the `PaymentSwitch` abstraction. It can return scenarios such as:

- approved
- insufficient funds
- switch unavailable
- system error

This makes transaction, POS, reversal, and ISO-style flows testable without connecting to real processors.

## Reversal Flow

Reversal handles controlled rollback of a successful transaction.

High-level flow:

```text
Find original transaction
Validate it is SUCCESSFUL and reversible
Create reversal request
Send reversal through PaymentSwitch abstraction
If approved:
    restore wallet balances
    append compensating ledger entries
    mark original transaction REVERSED
    mark reversal SUCCESSFUL
If declined:
    mark reversal FAILED
```

Duplicate reversal requests return the existing successful reversal instead of moving money again.

## Reconciliation Flow

Reconciliation asks:

```text
Do our internal transaction records match the external switch/provider records?
```

The reconciliation module compares internal transactions with external records using transaction references and supported external identifiers such as STAN/RRN where available. It classifies records as:

- `MATCHED`
- `MISMATCHED`
- `MISSING_INTERNAL`
- `MISSING_EXTERNAL`

Reconciliation is read/compare focused. It does not silently fix balances, create reversals, or move money.

## Payment and Webhook Flow

Payment initiation:

```text
Authenticated user
Validate amount and idempotency key
Create PaymentRequest
Create/link local Transaction
Call simulated PaymentProvider
Store provider reference
Apply valid status transition
Audit result
```

Payment verification queries the provider abstraction and updates state only through valid transitions.

Webhook processing:

```text
Receive callback
Validate provider and simulator signature
Reject or ignore duplicate provider event
Persist WebhookEvent
Find PaymentRequest
Apply valid status transition
Mark event PROCESSED or FAILED
Audit result
```

Old or out-of-order webhooks cannot overwrite terminal successful payment state incorrectly.

## Settlement

Settlement asks:

```text
Who owes who, and how much?
```

The settlement module creates settlement batches from eligible successful transactions. It calculates:

- gross amount
- fees
- net amount
- transaction count
- per-transaction settlement entries

Failed and reversed transactions are excluded. The same transaction cannot be settled twice.

This module tracks settlement obligations only. It does not call banks or move external money.

## Apache Fineract Integration

Fineract integration is kept under:

```text
integration/fineract/
```

It includes:

- `FineractConfig`: environment/config wrapper
- `FineractClient`: reusable HTTP client
- Fineract DTOs: request/response types
- customer, account, and transaction adapter services

The integration layer centralizes tenant/auth headers, timeout handling, error mapping, and request/response DTOs. Local wallet and ledger state are not silently changed just because Fineract returns success.

## Security Design

Security controls include:

- JWT authentication
- BCrypt password hashing
- role-based authorization with `CUSTOMER`, `AGENT`, and `ADMIN`
- disabled/suspended user login rejection
- object ownership checks for sensitive resources
- public route allow-listing
- validation annotations on request DTOs
- no password hash exposure in DTOs
- audit metadata sanitization for sensitive keywords
- clean JSON error responses
- protected admin-only endpoints
- webhook signature validation for simulator callbacks

Swagger/OpenAPI is public for demo convenience. In a production deployment, exposing API docs should be a conscious environment-specific decision.

## Financial Consistency Rules

The project follows these rules:

- Money values use `BigDecimal`, not `double` or `float`.
- Amounts must be positive.
- Wallet balances must not go negative.
- Financial operations run inside transactional service methods.
- Wallet mutation paths are protected for concurrent updates.
- Ledger entries must balance.
- Reversal appends compensating entries.
- Original ledger entries are not deleted during reversal.
- Idempotency keys prevent duplicate financial effects.
- Terminal payment states are protected from invalid webhook downgrades.
- Settlement excludes failed and reversed transactions.

## Environment Variables

Examples only. Do not commit real secrets.

```text
DB_URL=jdbc:postgresql://localhost:5432/agency_banking
DB_USERNAME=agency_user
DB_PASSWORD=change-me

JWT_SECRET=replace-with-at-least-32-character-secret

LEDGER_CLEARING_ACCOUNT_NUMBER=999999999999
PAYMENT_SIMULATOR_WEBHOOK_SECRET=local-test-secret

FINERACT_BASE_URL=http://localhost:8443/fineract-provider/api/v1
FINERACT_USERNAME=mifos
FINERACT_PASSWORD=password
FINERACT_TENANT=default
FINERACT_OFFICE_ID=1
FINERACT_SAVINGS_PRODUCT_ID=1
```

The project has profile-specific configuration files for local development, tests, and production-style environment variables.

## Running Locally

Start a local PostgreSQL database if using Docker Compose:

```powershell
docker compose up -d
```

Run tests:

```powershell
.\mvnw.cmd clean test
```

Start the API:

```powershell
.\mvnw.cmd spring-boot:run
```

Default local base URL:

```text
http://localhost:8080
```

Health check:

```text
GET http://localhost:8080/actuator/health
```

## Swagger / OpenAPI

Swagger UI:

```text
http://localhost:8080/swagger-ui/index.html
```

OpenAPI JSON:

```text
http://localhost:8080/v3/api-docs
```

To test protected endpoints in Swagger:

1. Register or log in.
2. Copy the JWT access token.
3. Click `Authorize`.
4. Enter `Bearer <token>`.
5. Call a protected endpoint.

## Example API Flow

A simple demo sequence:

1. Register a customer: `POST /api/auth/register`
2. Login: `POST /api/auth/login`
3. Copy the JWT.
4. Create customer profile: `POST /api/customers`
5. Create account: `POST /api/accounts`
6. Check wallet balance: `GET /api/wallets/account/{accountNumber}/balance`
7. Deposit funds: `POST /api/deposits`
8. Transfer to another account: `POST /api/transfers`
9. Check transaction: `GET /api/transactions/{reference}`
10. Inspect ledger records through tests/repository-backed flows.
11. Create and validate POS terminal.
12. Send ISO-style request through the switch simulator.
13. Reverse a successful transaction.
14. Run reconciliation with fake external records.
15. Create settlement batch for eligible transactions.

## Testing

Run:

```powershell
.\mvnw.cmd test
```

The test suite includes unit and integration coverage for:

- registration and login
- duplicate email handling
- password hashing
- authorization failures
- cross-user resource access rejection
- deposits
- transfers
- insufficient funds
- rollback behavior
- idempotency
- wallet concurrency protection
- balanced ledger entries
- reversal safety
- reconciliation statuses
- payment verification
- duplicate webhook protection
- settlement duplicate prevention
- Fineract request mapping and error handling

Tests use H2 in PostgreSQL compatibility mode for automated runs. PostgreSQL/Neon configuration is supported through environment variables.

## Important Limitations

- Payment switch integration is simulated.
- ISO 8583 support is educational and integration-ready, not production-certified.
- No live NIBSS, NIP, Interswitch, Unified Payments, or bank processor connection is included.
- Fineract integration is for dev/sandbox learning and mocked tests.
- No production card data is stored or processed.
- No PIN, PIN block, CVV, or Track 2 handling exists.
- No PCI-DSS production certification is implied.
- Settlement tracks obligations internally; it does not move external money.
- Reconciliation detects differences; it does not auto-correct balances.
- H2 tests are useful for CI speed but do not replace full PostgreSQL integration testing.

## Future Improvements

- Real processor sandbox integration where legitimate access is available
- NIBSS/NIP sandbox integration if official access becomes available
- Live Apache Fineract sandbox test profile
- Event-driven processing with a message queue
- Redis-backed idempotency and distributed locks
- Stronger secret management with Vault, AWS Secrets Manager, or similar
- Observability with structured logs, metrics, and dashboards
- Distributed tracing
- Production deployment pipeline
- PostgreSQL integration tests using a dedicated test database or Testcontainers
- More granular admin reporting for reconciliation and settlement
- Exportable audit and ledger reports

## Development Notes

This repository intentionally keeps business modules separated. For example, Fineract code stays under `integration/fineract`, payment provider logic stays behind provider abstractions, and switch behavior stays behind `PaymentSwitch`.

That separation makes the code easier to review, test, and extend without mixing local business rules with external provider details.

# agency-banking-payment-core-api
