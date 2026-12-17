# Saga Pattern — Java / Spring Boot / MySQL Microservices Lab

A compact, independently runnable microservice POC to learn **orchestrated Saga**, **compensation**, **idempotent participants**, **unknown ticketing outcomes**, and **reconciliation**.

Educational only: no actual flight seats, charges, or ticket issuance. NOT production-safe; read limitations below.

## Architecture

```text
POST /sagas               Saga Orchestrator :8080 → MySQL sagadb
     │
     ├── POST /bookings/{bookingId} ───── Booking     :8081 → MySQL bookingdb
     ├── POST /payments/{bookingId} ───── Payment     :8082 → MySQL paymentdb
     └── POST /tickets/{bookingId} ────── Ticketing   :8083 → MySQL ticketdb

Ticketing definite failure → refund payment → release booking
Ticketing TIMEOUT          → TICKET_UNKNOWN (do NOT automatically refund)
Ticketing outcome resolved → POST /sagas/{bookingId}/reconcile
```

Each service owns **its own schema** on one MySQL server. The orchestrator alone coordinates steps. No shared JPA entities or database joins. The services talk through synchronous REST for clarity.

## Requirements

- Docker Desktop with Compose. No Java or Maven install necessary for Docker-only setup.
- Ports 8080–8083 and 3307 available. (MySQL uses port 3307 on the host to avoid conflicting with an existing MySQL.)

## Run

```powershell
docker compose up --build -d
docker compose ps
docker compose logs -f saga-orchestrator
```

Initial image build may take time. MySQL database schemas are created on first volume initialization. Services may take a short time to become ready; wait until startup logs confirm they are serving before sending requests.

If you already have a MySQL volume from an earlier version, stop the application services and migrate its data before starting the booking service. Back up the database first, then run **only the migration that matches your current schema**:

```powershell
# Earlier inventory-service database:
Get-Content -Raw .\mysql\migrations\001-rename-inventory-to-booking.sql | docker compose exec -T mysql mysql -uroot -plocalroot

# Intermediate reservation-service database (use this instead if that is your current schema):
Get-Content -Raw .\mysql\migrations\001-rename-reservation-to-booking.sql | docker compose exec -T mysql mysql -uroot -plocalroot
```

These one-time migrations rename the existing participant table into `bookingdb.bookings`. Do not run either on a fresh installation.

## Quick automated smoke test

After the services are ready, run `python scripts/smoke_test.py`. It tests all four scenarios and reconciliation without installing pip packages.

## 1. Success

```powershell
curl.exe -X POST http://localhost:8080/sagas -H "Content-Type: application/json" -d '{"agent":"A100","amount":2000,"scenario":"SUCCESS"}'
```

Expected `status: COMPLETED`. Copy response `bookingId` (booking identifier).

```powershell
curl.exe http://localhost:8080/sagas/PASTE_BOOKING_ID
curl.exe http://localhost:8081/bookings/PASTE_BOOKING_ID
curl.exe http://localhost:8082/payments/PASTE_BOOKING_ID
curl.exe http://localhost:8083/tickets/PASTE_BOOKING_ID
```

Expected: booking `RESERVED`, payment `CHARGED`, ticket `ISSUED`, Saga `COMPLETED`.

## 2. Payment fails (definitely)

```powershell
curl.exe -X POST http://localhost:8080/sagas -H "Content-Type: application/json" -d '{"agent":"A100","amount":2000,"scenario":"PAYMENT_FAIL"}'
```

Expected `COMPENSATED`, booking `RELEASED`, and no payment record.

## 3. Ticket fails (definitely)

```powershell
curl.exe -X POST http://localhost:8080/sagas -H "Content-Type: application/json" -d '{"agent":"A100","amount":2000,"scenario":"TICKET_FAIL"}'
```

Expected `COMPENSATED`: booking `RELEASED`, payment `REFUNDED`, ticket absent.

## 4. Ticket outcome unknown (timeout)

```powershell
curl.exe -X POST http://localhost:8080/sagas -H "Content-Type: application/json" -d '{"agent":"A100","amount":2000,"scenario":"TICKET_TIMEOUT"}'
```

Expected `TICKET_UNKNOWN`, booking `RESERVED`, payment `CHARGED`, ticket `UNKNOWN`.

*Do not refund merely because the ticketing request timed out.*

Simulate investigation of the external ticketing system (substitute `PASTE_BOOKING_ID`):

```powershell
curl.exe -X POST "http://localhost:8083/tickets/PASTE_BOOKING_ID/resolve?status=ISSUED"
curl.exe -X POST "http://localhost:8080/sagas/PASTE_BOOKING_ID/reconcile"
```

Expected `COMPLETED`.

For another `TICKET_TIMEOUT` Saga resolve as `NOT_ISSUED` instead and reconcile; expected `COMPENSATED`, payment `REFUNDED`, booking `RELEASED`.

## Inspect MySQL (four separate schemas)

```powershell
docker compose exec mysql mysql -usaga -psaga -e "SELECT booking_id,status,scenario FROM sagadb.booking_sagas; SELECT booking_id,status FROM bookingdb.bookings; SELECT booking_id,status FROM paymentdb.payments; SELECT booking_id,status FROM ticketdb.tickets;"
```

For convenience the local MySQL endpoint is `localhost:3307`, user `saga`, password `saga`. **Credentials are deliberately insecure for local learning only.**

## How to build locally without Docker for Spring

Run `docker compose up -d mysql` and execute each service separately with Maven. Change the `DB_URL` to use `localhost:3307` for each service (the defaults in application.yml use 3306). Start booking, payment, ticketing, then orchestrator. Example:

```powershell
$env:DB_URL="jdbc:mysql://localhost:3307/bookingdb"
cd booking-service
mvn spring-boot:run
```

## Learning checkpoints

- `@Transactional` within Payment does **not** roll back Booking in a different database.
- Compensation is a new action (`REFUNDED` / `RELEASED`), not SQL rollback.
- Saga coordinator saves state in `sagadb` after each known successful step.
- Participant operations use `bookingId` as the idempotency key (retrying a recorded operation does not repeat it).
- `TICKET_UNKNOWN` deliberately pauses compensation pending reconciliation.
- Each service is separately deployable and independently persists its own records.

## Important limitations — not production-ready

1. **Crash gap / double processing:** The coordinator is synchronous and does **not** have a durable command/outbox worker, lease/claim mechanism or reliable resumption after a crash. A process may crash after an external side effect and before saving its new Saga status. A robust implementation would reconcile before retrying.
2. **Payment uncertain:** Transport errors during payment result in `COMPENSATION_FAILED` with a warning to inspect; this is a *manual-investigation marker*, not proof compensation failed. Production designs should use a `PAYMENT_UNKNOWN` state and query the provider. The lab avoids automatically refunding unknown payments.
3. **Compensation recovery:** A failed refund or release is recorded but not automatically retried. Production implementations need idempotent, durable compensation commands and recovery workers.
4. **Concurrency:** Orchestrator optimistic locking helps detect concurrent database writes, but not exactly-once remote side effects. There is no cross-instance processing lease. Do not call reconcilers simultaneously in production.
5. **Security:** No authentication/authorization, TLS, secret management or PII handling. Never expose these demo endpoints publicly.
6. **Business realism:** The booking service tracks booking holds, not seat-capacity accounting. Payment and ticketing are simulations; real financial refunds and ticketing voids require provider-specific workflows.
7. **Schema lifecycle:** `ddl-auto: update` and MySQL root credentials are only for local training. Use Flyway/Liquibase, least privilege, and real secret management in production.
8. **API resilience:** Simplified HTTP status policies; no observability, jittered retry, DLQ or outbox.

## Git / GitHub

The standalone Git repository has an initial local commit. The download ZIP excludes `.git` for portability; initialize your checkout with:

```powershell
git init
git add .
git commit -m "Initial saga pattern microservices POC"
```

To publish **your own** GitHub repository (nothing is pushed automatically):

```powershell
git branch -M main
git remote add origin https://github.com/YOUR_USERNAME/saga-pattern.git
git push -u origin main
```
