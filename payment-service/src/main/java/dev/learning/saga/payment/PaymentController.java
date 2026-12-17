package dev.learning.saga.payment;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/payments")
public class PaymentController {
    private final PaymentRepository repository;

    public PaymentController(PaymentRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/{bookingId}")
    @Transactional
    public Payment charge(
            @PathVariable String bookingId,
            @RequestParam BigDecimal amount,
            @RequestParam(defaultValue = "false") boolean fail) {
        // Check persistent result BEFORE simulated fail, so retries are idempotent.
        var existing = repository.findById(bookingId);
        if (existing.isPresent()) {
            return existing.get();
        }
        if (fail) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulated definitive payment rejection");
        }
        if (amount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount must be positive");
        }
        return repository.save(new Payment(bookingId, amount));
    }

    @PostMapping("/{bookingId}/refund")
    @Transactional
    public Payment refund(@PathVariable String bookingId) {
        Payment payment = repository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        payment.status = Payment.Status.REFUNDED;
        return repository.save(payment);
    }

    @GetMapping("/{bookingId}")
    public Payment get(@PathVariable String bookingId) {
        return repository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
