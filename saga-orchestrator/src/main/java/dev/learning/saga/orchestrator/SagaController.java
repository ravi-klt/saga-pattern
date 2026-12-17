package dev.learning.saga.orchestrator;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/sagas")
public class SagaController {
    private final SagaService service;

    public SagaController(SagaService service) {
        this.service = service;
    }

    public record NewBooking(String agent, BigDecimal amount, BookingSaga.Scenario scenario) {
    }

    @PostMapping
    public BookingSaga start(@RequestBody NewBooking request) {
        BookingSaga.Scenario scenario =
                request.scenario() == null ? BookingSaga.Scenario.SUCCESS : request.scenario();
        return service.start(request.agent(), request.amount(), scenario);
    }

    @GetMapping("/{bookingId}")
    public BookingSaga get(@PathVariable String bookingId) {
        return service.get(bookingId);
    }

    @PostMapping("/{bookingId}/reconcile")
    public BookingSaga reconcile(@PathVariable String bookingId) {
        return service.reconcile(bookingId);
    }
}
