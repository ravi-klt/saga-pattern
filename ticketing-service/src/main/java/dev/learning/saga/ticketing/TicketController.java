package dev.learning.saga.ticketing;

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
@RequestMapping("/tickets")
public class TicketController {
    private final TicketRepository repository;

    public TicketController(TicketRepository repository) {
        this.repository = repository;
    }

    public enum Outcome {
        SUCCESS,
        FAIL,
        TIMEOUT
    }

    @PostMapping("/{bookingId}")
    @Transactional
    public org.springframework.http.ResponseEntity<Ticket> issue(
            @PathVariable String bookingId,
            @RequestParam Outcome outcome) {
        var existing = repository.findById(bookingId);
        if (existing.isPresent()) {
            Ticket ticket = existing.get();
            if (ticket.status == Ticket.Status.UNKNOWN) {
                return org.springframework.http.ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(ticket);
            }
            if (ticket.status == Ticket.Status.NOT_ISSUED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket definitively not issued");
            }
            return org.springframework.http.ResponseEntity.ok(ticket);
        }
        if (outcome == Outcome.FAIL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulated definitive ticketing failure");
        }
        if (outcome == Outcome.TIMEOUT) {
            Ticket ticket = repository.save(new Ticket(bookingId, Ticket.Status.UNKNOWN));
            return org.springframework.http.ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(ticket);
        }
        return org.springframework.http.ResponseEntity.ok(
                repository.save(new Ticket(bookingId, Ticket.Status.ISSUED)));
    }

    @GetMapping("/{bookingId}")
    public Ticket get(@PathVariable String bookingId) {
        return repository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/{bookingId}/resolve")
    @Transactional
    public Ticket resolve(@PathVariable String bookingId, @RequestParam Ticket.Status status) {
        if (status == Ticket.Status.UNKNOWN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose ISSUED or NOT_ISSUED");
        }
        Ticket ticket = repository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (ticket.status != Ticket.Status.UNKNOWN && ticket.status != status) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot reverse resolved outcome");
        }
        ticket.status = status;
        return repository.save(ticket);
    }
}
