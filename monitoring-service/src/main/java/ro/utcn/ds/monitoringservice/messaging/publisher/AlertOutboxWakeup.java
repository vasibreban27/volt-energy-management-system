package ro.utcn.ds.monitoringservice.messaging.publisher;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Publishes a new alert right after its transaction commits instead of waiting for the next poll.
 *
 * <p>The publish runs on its own thread. Running it on the RabbitMQ listener thread would stall
 * measurement ingestion whenever the broker is slow to confirm. Bursts of alerts collapse into a
 * single pending run.
 */
@Component
@Profile("messaging")
public class AlertOutboxWakeup {
    private static final Logger log = LoggerFactory.getLogger(AlertOutboxWakeup.class);
    private final AlertOutboxPublisher publisher;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("alert-outbox-wakeup").daemon().factory());
    private final AtomicBoolean scheduled = new AtomicBoolean();

    public AlertOutboxWakeup(AlertOutboxPublisher publisher) {
        this.publisher = publisher;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAlertCreated(AlertCreated event) {
        if (!scheduled.compareAndSet(false, true)) return;
        executor.execute(() -> {
            scheduled.set(false);
            try {
                publisher.publishPending();
            } catch (RuntimeException exception) {
                // The durable outbox remains pending and the scheduled poll retries it.
                log.warn("Immediate alert publish failed for deviceId={} hourStart={}: {}",
                        event.deviceId(), event.hourStart(), exception.getMessage());
            }
        });
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
