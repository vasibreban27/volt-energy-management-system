package ro.utcn.ds.userservice.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("messaging")
@RequiredArgsConstructor
public class UserSnapshotRequestConsumer {
    private final UserSnapshotService snapshots;

    @RabbitListener(queues = "sync.user.snapshot-requests")
    public void onRequest(String ignored) {
        log.info("Queued current user snapshots for device-service: {}", snapshots.enqueueCurrentUsers());
    }
}
