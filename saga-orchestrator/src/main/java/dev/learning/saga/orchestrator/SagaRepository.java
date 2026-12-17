package dev.learning.saga.orchestrator;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SagaRepository extends JpaRepository<BookingSaga, String> {
}
