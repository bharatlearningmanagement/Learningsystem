package com.lms.exam.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionException;

@Component
public class OutboxEventPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxEventPublisher.class);
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transactions;
    private final int maxAttempts;

    public OutboxEventPublisher(
            JdbcTemplate jdbc,
            KafkaTemplate<String, String> kafka,
            TransactionTemplate transactions,
            @Value("${outbox.max-attempts:8}") int maxAttempts) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transactions = transactions;
        this.maxAttempts = maxAttempts;
    }

    @Scheduled(fixedDelayString = "${outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {
        List<OutboxMessage> events = transactions.execute(status -> claimBatch());
        if (events == null) return;
        events.forEach(this::send);
    }

    private List<OutboxMessage> claimBatch() {
        List<OutboxMessage> events = jdbc.query("""
                SELECT id, aggregate_id, event_type, payload, retry_count
                FROM outbox_events
                WHERE ((event_status = 'PENDING' AND next_attempt_at <= CURRENT_TIMESTAMP)
                    OR (event_status = 'PROCESSING' AND locked_until < CURRENT_TIMESTAMP))
                ORDER BY created_at
                FOR UPDATE SKIP LOCKED
                LIMIT 50
                """, (rs, row) -> new OutboxMessage(
                rs.getObject("id", UUID.class),
                rs.getObject("aggregate_id", UUID.class),
                rs.getString("event_type"),
                rs.getString("payload"),
                rs.getInt("retry_count")));
        for (OutboxMessage event : events) {
            jdbc.update("""
                    UPDATE outbox_events
                    SET event_status = 'PROCESSING', locked_until = CURRENT_TIMESTAMP + INTERVAL '1 minute'
                    WHERE id = ?
                    """, event.id());
        }
        return events;
    }

    private void send(OutboxMessage event) {
        try {
            kafka.send(event.eventType(), event.aggregateId().toString(), event.payload())
                    .whenComplete((result, failure) -> {
                        if (failure == null) {
                            markPublished(event.id());
                        } else {
                            handleFailure(event, failure);
                        }
                    });
        } catch (RuntimeException exception) {
            handleFailure(event, exception);
        }
    }

    private void handleFailure(OutboxMessage event, Throwable failure) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                ? failure.getCause() : failure;
        int nextAttempt = event.retryCount() + 1;
        if (nextAttempt >= maxAttempts) {
            try {
                kafka.send(event.eventType() + ".DLT", event.aggregateId().toString(), event.payload())
                        .whenComplete((result, deadLetterFailure) -> {
                            if (deadLetterFailure == null) {
                                markDead(event.id(), cause);
                            } else {
                                scheduleRetry(event.id(), nextAttempt, deadLetterFailure);
                            }
                        });
            } catch (RuntimeException exception) {
                scheduleRetry(event.id(), nextAttempt, exception);
            }
            return;
        }
        scheduleRetry(event.id(), nextAttempt, cause);
    }

    private void markPublished(UUID eventId) {
        transactions.executeWithoutResult(status -> jdbc.update("""
                UPDATE outbox_events
                SET event_status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP,
                    locked_until = NULL, last_error = NULL
                WHERE id = ?
                """, eventId));
        log.info("Published outbox event eventId={}", eventId);
    }

    private void markDead(UUID eventId, Throwable failure) {
        transactions.executeWithoutResult(status -> jdbc.update("""
                UPDATE outbox_events
                SET event_status = 'DEAD', locked_until = NULL, retry_count = retry_count + 1,
                    last_error = ?
                WHERE id = ?
                """, errorMessage(failure), eventId));
        log.error("Moved outbox event to dead-letter topic eventId={}", eventId);
    }

    private void scheduleRetry(UUID eventId, int attempts, Throwable failure) {
        long delaySeconds = Math.min(300L, 1L << Math.min(attempts, 8));
        transactions.executeWithoutResult(status -> jdbc.update("""
                UPDATE outbox_events
                SET event_status = 'PENDING', locked_until = NULL, retry_count = ?,
                    next_attempt_at = CURRENT_TIMESTAMP + (? * INTERVAL '1 second'),
                    last_error = ?
                WHERE id = ?
                """, attempts, delaySeconds, errorMessage(failure), eventId));
        log.warn("Scheduled outbox retry eventId={} attempts={}", eventId, attempts);
    }

    private String errorMessage(Throwable failure) {
        String message = failure.getMessage();
        if (message == null) return failure.getClass().getSimpleName();
        return message.substring(0, Math.min(message.length(), 2000));
    }

    private record OutboxMessage(UUID id, UUID aggregateId, String eventType, String payload, int retryCount) {
    }
}
