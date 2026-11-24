package ro.utcn.ds.deviceservice.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@Profile("messaging")
@RequiredArgsConstructor
public class UserSnapshotRequester {
    private final RabbitTemplate rabbit;
    private boolean requested;

    @Scheduled(initialDelay = 2_000, fixedDelay = 5_000)
    public void requestOnce() {
        if (requested) return;
        try {
            rabbit.setMandatory(true);
            CorrelationData confirmation = new CorrelationData(UUID.randomUUID().toString());
            rabbit.convertAndSend("sync.events", "user.snapshot.request", "{}", confirmation);
            CorrelationData.Confirm result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
            if (!result.isAck() || confirmation.getReturned() != null) {
                throw new IllegalStateException("User snapshot request was not routed");
            }
            requested = true;
            log.info("Requested current user list from user-service");
        } catch (Exception exception) {
            log.warn("User snapshot request failed; retrying in 5 seconds: {}", exception.getMessage());
        }
    }
}
