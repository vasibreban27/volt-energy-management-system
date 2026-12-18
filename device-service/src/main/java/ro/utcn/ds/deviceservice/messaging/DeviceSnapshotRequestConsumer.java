package ro.utcn.ds.deviceservice.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("messaging")
@RequiredArgsConstructor
public class DeviceSnapshotRequestConsumer {
    private final DeviceSnapshotService snapshots;

    @RabbitListener(queues = "sync.simulator.snapshot-requests")
    public void onRequest(String ignored) {
        log.info("Queued current device snapshots for simulator: {}", snapshots.enqueueCurrentDevices());
    }
}
