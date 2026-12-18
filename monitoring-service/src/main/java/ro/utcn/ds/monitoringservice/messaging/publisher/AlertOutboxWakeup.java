package ro.utcn.ds.monitoringservice.messaging.publisher;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Profile("messaging")
@RequiredArgsConstructor
public class AlertOutboxWakeup {
    private static final Logger log = LoggerFactory.getLogger(AlertOutboxWakeup.class);
    private final AlertOutboxPublisher publisher;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAlertCreated(AlertCreated event) {
        try {
            publisher.publishPending();
        } catch (RuntimeException exception) {
            // The durable outbox remains pending and the scheduled poll retries it.
            log.warn("Immediate alert publish failed for deviceId={} hourStart={}: {}",
                    event.deviceId(), event.hourStart(), exception.getMessage());
        }
    }
}
