package dev.learning.saga.payment;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "payments")
public class Payment {
    @Id
    public String bookingId;

    public BigDecimal amount;

    @Enumerated(EnumType.STRING)
    public Status status;

    public enum Status {
        CHARGED,
        REFUNDED
    }

    protected Payment() {
    }

    public Payment(String bookingId, BigDecimal amount) {
        this.bookingId = bookingId;
        this.amount = amount;
        this.status = Status.CHARGED;
    }
}
