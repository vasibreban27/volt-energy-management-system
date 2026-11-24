package ro.utcn.ds.simulator.generator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ro.utcn.ds.simulator.device.DeviceRegistry;
import ro.utcn.ds.simulator.messaging.MessagePublisher;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class MeasurementGenerator {
    private static final Logger log = LoggerFactory.getLogger(MeasurementGenerator.class);

    private final DeviceRegistry devices;
    private final MessagePublisher publisher;
    private final JsonMapper mapper;
    private final SyntheticEnergy energy;
    private final Map<UUID, Double> baseLoadsKw = new HashMap<>();
    private final Map<UUID, String> pending = new HashMap<>();

    public MeasurementGenerator(DeviceRegistry devices, MessagePublisher publisher,
            JsonMapper mapper, SyntheticEnergy energy) {
        this.devices = devices;
        this.publisher = publisher;
        this.mapper = mapper;
        this.energy = energy;
    }

    @Scheduled(initialDelay = 5_000, fixedDelayString = "${simulator.interval:10m}")
    public void publishForActiveDevices() {
        var active = new HashSet<>(devices.activeIds());
        baseLoadsKw.keySet().retainAll(active);
        pending.keySet().retainAll(active);
        Instant now = Instant.now();
        int published = 0;
        for (UUID id : active) {
            String json = pending.computeIfAbsent(id, ignored -> {
                double baseKw = baseLoadsKw.computeIfAbsent(id,
                        key -> ThreadLocalRandom.current().nextDouble(0.4, 1.2));
                double fluctuation = ThreadLocalRandom.current().nextDouble(0.95, 1.05);
                return mapper.writeValueAsString(Map.of(
                        "timestamp", now.toEpochMilli(),
                        "device_id", id.toString(),
                        "measurement_value", energy.forInterval(now, baseKw, fluctuation)));
            });
            try {
                publisher.publishReading(json);
                pending.remove(id);
                published++;
            } catch (RuntimeException exception) {
                // Retry the same message so monitoring can deduplicate it.
                log.warn("Could not publish reading for {}: {}", id, exception.getMessage());
            }
        }
        if (published > 0) log.info("Published readings for {} devices", published);
    }
}
