# Agency Banking & Payment Core API Demo Flow

This guide is for a short technical interview or portfolio walkthrough using Swagger and the Postman collection.

## Before The Demo

1. Start PostgreSQL or configure a Neon database.
2. Set local environment variables such as `JWT_SECRET` and `PAYMENT_SIMULATOR_WEBHOOK_SECRET`.
3. Start the API:

```powershell
.\mvnw.cmd spring-boot:run
```

4. Open Swagger:

```text
http://localhost:8080/swagger-ui/index.html
```

5. Import:

```text
postman/Agency-Banking-Payment-Core-API.postman_collection.json
postman/Agency-Banking-Local.postman_environment.json
```

## Recommended Live Demo Sequence

1. Start Spring Boot.
2. Open Swagger or Postman.
3. Register Customer 1.
4. Login Customer 1.
5. Create Customer 1 profile.
6. Create Customer 1 account.
7. Explain wallet balance lookup. Wallet creation is currently service-level/internal, so a pure Postman flow requires a pre-created wallet or an API endpoint added later.
8. Register Customer 2.
9. Create Customer 2 profile and account.
10. Deposit 100000 NGN into Customer 1 after wallets exist.
11. Transfer 10000 NGN from Customer 1 to Customer 2.
12. Show balances with the admin wallet balance endpoint.
13. Show transaction record.
14. Explain ledger debit/credit behavior from the automated tests and ledger module.
15. Register Agent.
16. Create Agent profile.
17. Create POS terminal.
18. Demonstrate the switch simulator concept. ISO 8583 and switch simulator flows are service-level/internal and covered by tests, not exposed through a REST controller.
19. Explain reversal. Reversal service exists and is tested, but no REST controller is currently exposed.
20. Explain restored balance and compensating ledger entries through tests.
21. Explain reconciliation. Reconciliation service exists and is tested, but no REST controller is currently exposed.
22. Demonstrate payment initiation, payment verification, webhook idempotency, and duplicate webhook safety.
23. Show settlement batch with an admin JWT if eligible transactions exist.
24. Explain the Fineract integration layer. Fineract is isolated under `integration/fineract` and tested at service/client level; no public Fineract controller is exposed.

Keep the live walkthrough focused: auth, customer/account, transaction safety, POS registration, payment/webhook, and settlement are enough for most interviews.

## Interview Talking Points

- Transaction tells us what happened.
- Ledger gives the accounting entries.
- Idempotency prevents duplicate money movement.
- `@Transactional` prevents partial financial updates.
- Wallet versioning and write locks help protect balances against concurrent updates.
- Reversal creates compensating ledger entries instead of deleting history.
- Reconciliation compares our records with external processor records.
- Settlement determines financial obligations after transactions are processed.
- `PaymentSwitch` lets the backend swap the simulator for a real processor adapter later.
- Fineract is isolated behind an integration layer so local business logic does not depend directly on an external core banking API.

## Honesty Notes

- Switch integration is simulated.
- ISO 8583 implementation is educational and integration-ready portfolio work.
- There is no live NIBSS, NIP, Interswitch, Unified Payments, or production switch connection.
- Fineract integration is portfolio/dev work and uses mocked tests unless a real sandbox is configured later.
- Fake/test payment data only.
- No PIN, PIN block, CVV, Track 2, or production card data is handled.

## Internal-Only Areas Not Exposed In Postman

The current backend does not expose REST endpoints for these modules:

- ISO 8583 request execution
- switch simulator scenario switching
- reversal creation
- reconciliation runs
- Apache Fineract integration calls
- wallet creation
- POS blocking/inactivation

Those areas are covered by service and integration tests. The Postman collection only includes real exposed HTTP endpoints.
