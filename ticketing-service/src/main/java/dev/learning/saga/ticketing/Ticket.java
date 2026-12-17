package dev.learning.saga.ticketing;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "tickets")
public class Ticket {
    @Id
    public String bookingId;

    @Enumerated(EnumType.STRING)
    public Status status;

    public enum Status {
        ISSUED,
        UNKNOWN,
        NOT_ISSUED
    }

    protected Ticket() {
    }

    public Ticket(String bookingId, Status status) {
        this.bookingId = bookingId;
        this.status = status;
    }
}
