package dev.learning.saga.orchestrator;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SagaService {
    private final SagaRepository repository;
    private final RestClient booking;
    private final RestClient payment;
    private final RestClient ticketing;

    public SagaService(
            SagaRepository repository,
            RestClient.Builder builder,
            @Value("${services.booking}") String bookingUrl,
            @Value("${services.payment}") String paymentUrl,
            @Value("${services.ticketing}") String ticketingUrl) {
        this.repository = repository;
        // Request timeout is configured globally with a request factory in SagaConfig.
        this.booking = builder.clone().baseUrl(bookingUrl).build();
        this.payment = builder.clone().baseUrl(paymentUrl).build();
        this.ticketing = builder.clone().baseUrl(ticketingUrl).build();
    }

    public BookingSaga start(String agent, BigDecimal amount, BookingSaga.Scenario scenario) {
        if (agent == null || agent.isBlank() || amount == null || amount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide agent and positive amount");
        }
        BookingSaga saga =
                repository.save(new BookingSaga(UUID.randomUUID().toString(), agent, amount, scenario));
        return advance(saga);
    }

    private BookingSaga advance(BookingSaga saga) {
        try {
            if (saga.status == BookingSaga.Status.NEW) {
                booking.post()
                        .uri("/bookings/{bookingId}", saga.bookingId)
                        .retrieve()
                        .toBodilessEntity();
                saga = update(saga, BookingSaga.Status.RESERVED, null);
            }
            if (saga.status == BookingSaga.Status.RESERVED) {
                try {
                    String bookingId = saga.bookingId;
                    BigDecimal paymentAmount = saga.amount;
                    boolean failPayment = saga.scenario == BookingSaga.Scenario.PAYMENT_FAIL;
                    payment.post()
                            .uri(builder -> builder
                                    .path("/payments/{bookingId}")
                                    .queryParam("amount", paymentAmount)
                                    .queryParam("fail", failPayment)
                                    .build(bookingId))
                            .retrieve()
                            .toBodilessEntity();
                    saga = update(saga, BookingSaga.Status.PAID, null);
                } catch (RestClientResponseException exception) {
                    if (exception.getStatusCode().value() == 409) {
                        return compensate(saga, "Payment definitively rejected");
                    }
                    return update(
                            saga,
                            BookingSaga.Status.COMPENSATION_FAILED,
                            "Payment outcome unknown; reconcile before compensating");
                }
            }
            if (saga.status == BookingSaga.Status.PAID) {
                String outcome =
                        switch (saga.scenario) {
                            case TICKET_FAIL -> "FAIL";
                            case TICKET_TIMEOUT -> "TIMEOUT";
                            default -> "SUCCESS";
                        };
                String bookingId = saga.bookingId;
                try {
                    ticketing.post()
                            .uri(builder -> builder
                                    .path("/tickets/{bookingId}")
                                    .queryParam("outcome", outcome)
                                    .build(bookingId))
                            .retrieve()
                            .toBodilessEntity();
                    return update(saga, BookingSaga.Status.COMPLETED, null);
                } catch (RestClientResponseException exception) {
                    if (exception.getStatusCode().value() == 409) {
                        return compensate(saga, "Ticketing definitely failed");
                    }
                    return update(
                            saga,
                            BookingSaga.Status.TICKET_UNKNOWN,
                            "Ticketing outcome unknown; reconcile first");
                }
            }
        } catch (Exception exception) {
            // Fail safely: a transport error can mean the remote side effect happened.
            return update(
                    saga,
                    BookingSaga.Status.COMPENSATION_FAILED,
                    "Uncertain remote outcome at "
                            + saga.status
                            + ": "
                            + exception.getClass().getSimpleName()
                            + ". Manual investigation required.");
        }
        return saga;
    }

    private BookingSaga compensate(BookingSaga saga, String reason) {
        saga = update(saga, BookingSaga.Status.COMPENSATION_PENDING, reason);
        try {
            // Only refund if payment was confirmed. Here, PAID is the state before compensation.
            // For ticket failure, PAID; for payment failure, RESERVED.
            if (reason.startsWith("Ticketing")) {
                payment.post()
                        .uri("/payments/{bookingId}/refund", saga.bookingId)
                        .retrieve()
                        .toBodilessEntity();
            }
            booking.post()
                    .uri("/bookings/{bookingId}/release", saga.bookingId)
                    .retrieve()
                    .toBodilessEntity();
            return update(saga, BookingSaga.Status.COMPENSATED, reason);
        } catch (Exception exception) {
            return update(
                    saga,
                    BookingSaga.Status.COMPENSATION_FAILED,
                    "Compensation needs inspection: " + exception.getMessage());
        }
    }

    public BookingSaga reconcile(String bookingId) {
        BookingSaga saga = get(bookingId);
        if (saga.status != BookingSaga.Status.TICKET_UNKNOWN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Only TICKET_UNKNOWN is reconcilable in this lab");
        }
        try {
            TicketState state =
                    ticketing.get()
                            .uri("/tickets/{bookingId}", saga.bookingId)
                            .retrieve()
                            .body(TicketState.class);
            if (state == null || state.status() == null || "UNKNOWN".equals(state.status())) {
                return saga;
            }
            if ("ISSUED".equals(state.status())) {
                return update(saga, BookingSaga.Status.COMPLETED, "Confirmed issued by ticketing");
            }
            if ("NOT_ISSUED".equals(state.status())) {
                return compensate(
                        saga, "Ticketing definitively not issued after reconciliation");
            }
            return saga;
        } catch (Exception exception) {
            return update(
                    saga,
                    BookingSaga.Status.TICKET_UNKNOWN,
                    "Reconciliation failed: " + exception.getClass().getSimpleName());
        }
    }

    public record TicketState(String bookingId, String status) {
    }

    public BookingSaga get(String bookingId) {
        return repository.findById(bookingId)
                .orElseThrow(
                        () -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Saga missing"));
    }

    private BookingSaga update(
            BookingSaga saga, BookingSaga.Status status, String error) {
        saga.status = status;
        saga.lastError = error;
        saga.updatedAt = Instant.now();
        return repository.saveAndFlush(saga);
    }
}
