package dev.learning.saga.orchestrator;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "booking_sagas")
public class BookingSaga {
    @Id
    public String bookingId;

    public String agent;
    public BigDecimal amount;

    @Enumerated(EnumType.STRING)
    public Status status;

    @Enumerated(EnumType.STRING)
    public Scenario scenario;

    public String lastError;
    public Instant updatedAt;

    @Version
    public Long version;

    public enum Status {
        NEW,
        RESERVED,
        PAID,
        TICKET_UNKNOWN,
        COMPLETED,
        COMPENSATION_PENDING,
        COMPENSATED,
        COMPENSATION_FAILED
    }

    public enum Scenario {
        SUCCESS,
        PAYMENT_FAIL,
        TICKET_FAIL,
        TICKET_TIMEOUT
    }

    protected BookingSaga() {
    }

    public BookingSaga(String bookingId, String agent, BigDecimal amount, Scenario scenario) {
        this.bookingId = bookingId;
        this.agent = agent;
        this.amount = amount;
        this.scenario = scenario;
        this.status = Status.NEW;
        this.updatedAt = Instant.now();
    }
}
