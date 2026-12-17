# Saga learning scenarios

| Input | Order state | Booking | Payment | Ticket |
| --- | --- | --- | --- | --- |
| SUCCESS | COMPLETED | RESERVED | CHARGED | ISSUED |
| PAYMENT_FAIL | COMPENSATED | RELEASED | none | none |
| TICKET_FAIL | COMPENSATED | RELEASED | REFUNDED | none |
| TICKET_TIMEOUT | TICKET_UNKNOWN | RESERVED | CHARGED | UNKNOWN |
| TIMEOUT then resolve ISSUED / reconcile | COMPLETED | RESERVED | CHARGED | ISSUED |
| TIMEOUT then resolve NOT_ISSUED / reconcile | COMPENSATED | RELEASED | REFUNDED | NOT_ISSUED |

**Business correctness:** Unknown outcomes pause irreversible compensation. Definitive failure triggers idempotent compensations. A compensation request is still a business operation and may fail; this lab records that possibility.
