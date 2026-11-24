package ro.utcn.ds.simulator.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SnapshotRequester {
    private static final Logger log = LoggerFactory.getLogger(SnapshotRequester.class);
    private final MessagePublisher publisher;
    private boolean requested;

    public SnapshotRequester(MessagePublisher publisher) {
        this.publisher = publisher;
    }

    @Scheduled(initialDelay = 2_000, fixedDelay = 5_000)
    public void requestOnce() {
        if (requested) return;
        try {
            publisher.requestDeviceSnapshot();
            requested = true;
            log.info("Requested current device list from device-service");
        } catch (RuntimeException exception) {
            log.warn("Device list request failed; retrying in 5 seconds: {}", exception.getMessage());
        }
    }
}
