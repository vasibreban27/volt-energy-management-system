package ro.utcn.ds.simulator.generator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ro.utcn.ds.simulator.device.DeviceRegistry;
import ro.utcn.ds.simulator.device.SimulatorPartition;
import ro.utcn.ds.simulator.messaging.MessagePublisher;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

@Component
public class MeasurementGenerator {
    private static final Logger log = LoggerFactory.getLogger(MeasurementGenerator.class);

    private record PendingReading(String json, Instant timestamp, BigDecimal value,
                                  SyntheticEnergy.Profile profile) {}

    private final DeviceRegistry devices;
    private final MessagePublisher publisher;
    private final JsonMapper mapper;
    private final SyntheticEnergy energy;
    private final SimulatorPartition partition;
    private final Map<UUID, PendingReading> pending = new HashMap<>();
    private final Map<UUID, Instant> lastPublished = new HashMap<>();

    public MeasurementGenerator(DeviceRegistry devices, MessagePublisher publisher,
            JsonMapper mapper, SyntheticEnergy energy, SimulatorPartition partition) {
        this.devices = devices;
        this.publisher = publisher;
        this.mapper = mapper;
        this.energy = energy;
        this.partition = partition;
    }

    @Scheduled(initialDelay = 5_000, fixedDelayString = "${simulator.interval:10m}")
    public void publishForActiveDevices() {
        publishForActiveDevices(Instant.now());
    }

    public void publishForActiveDevices(Instant now) {
        var active = devices.activeDevices();
        var activeIds = new HashSet<UUID>();
        active.forEach(device -> activeIds.add(device.id()));
        pending.keySet().retainAll(activeIds);
        lastPublished.keySet().retainAll(activeIds);
        Instant slot = energy.slotStart(now);
        int published = 0;
        for (var device : active) {
            UUID id = device.id();
            if (!partition.owns(id)) continue;
            if (!pending.containsKey(id) && !slot.isAfter(lastPublished.getOrDefault(id, Instant.MIN))) continue;
            PendingReading reading = pending.computeIfAbsent(id, ignored -> {
                BigDecimal value = energy.forInterval(id, device.name(), slot);
                String json = mapper.writeValueAsString(Map.of(
                        "timestamp", slot.toEpochMilli(),
                        "device_id", id.toString(),
                        "measurement_value", value));
                return new PendingReading(json, slot, value, energy.profileFor(device.name()));
            });
            try {
                publisher.publishReading(reading.json());
                pending.remove(id);
                lastPublished.put(id, reading.timestamp());
                published++;
                log.info("Published measurement deviceId={} profile={} timestamp={} energyKwh={} simulatorInstance={}/{}",
                        id, reading.profile(), reading.timestamp(), reading.value(),
                        partition.index(), partition.count());
            } catch (RuntimeException exception) {
                log.warn("Could not publish reading for {}: {}", id, exception.getMessage());
            }
        }
        if (published > 0) log.info("Published readings for {} devices", published);
    }
}
