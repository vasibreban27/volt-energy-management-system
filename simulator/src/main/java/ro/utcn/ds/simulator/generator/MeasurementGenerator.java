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
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/**
 * Publishes one reading per owned device and time slot.
 *
 * <p>Each run publishes every slot from the one after the last confirmed reading up to the current
 * slot, in order. A failed publish or a delayed run therefore leaves no gap in the hourly totals:
 * the next run catches up. Values are deterministic per device and slot, so a retried reading is
 * identical to the one that failed, and monitoring ignores any duplicate.
 */
@Component
public class MeasurementGenerator {
    private static final Logger log = LoggerFactory.getLogger(MeasurementGenerator.class);
    /** Upper bound for catching up after a long broker outage; older slots are skipped with a warning. */
    static final int MAX_CATCH_UP_SLOTS = 36;

    private final DeviceRegistry devices;
    private final MessagePublisher publisher;
    private final JsonMapper mapper;
    private final SyntheticEnergy energy;
    private final SimulatorPartition partition;
    /** The next slot to publish per device: one after the last confirmed reading. */
    private final Map<UUID, Instant> nextSlot = new HashMap<>();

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
        nextSlot.keySet().retainAll(activeIds);
        Instant current = energy.slotStart(now);
        Duration step = energy.slotLength();
        int published = 0;
        for (var device : active) {
            if (!partition.owns(device.id())) continue;
            // A newly discovered device starts with the current slot.
            Instant next = nextSlot.computeIfAbsent(device.id(), ignored -> current);
            Instant oldestAllowed = current.minus(step.multipliedBy(MAX_CATCH_UP_SLOTS - 1L));
            if (next.isBefore(oldestAllowed)) {
                log.warn("Skipping readings for deviceId={} from {} to {}: outage longer than {} slots",
                        device.id(), next, oldestAllowed, MAX_CATCH_UP_SLOTS);
                next = oldestAllowed;
            }
            for (Instant slot = next; !slot.isAfter(current); slot = slot.plus(step)) {
                if (!publish(device, slot)) break;
                nextSlot.put(device.id(), slot.plus(step));
                published++;
            }
        }
        if (published > 0) log.info("Published {} readings", published);
    }

    private boolean publish(DeviceRegistry.ActiveDevice device, Instant slot) {
        UUID id = device.id();
        BigDecimal value = energy.forInterval(id, device.name(), slot);
        String json = mapper.writeValueAsString(Map.of(
                "timestamp", slot.toEpochMilli(),
                "device_id", id.toString(),
                "measurement_value", value));
        try {
            publisher.publishReading(json);
        } catch (RuntimeException exception) {
            log.warn("Could not publish reading for deviceId={} slot={}; retrying on the next run: {}",
                    id, slot, exception.getMessage());
            return false;
        }
        log.info("Published measurement deviceId={} profile={} timestamp={} energyKwh={} simulatorInstance={}/{}",
                id, energy.profileFor(device.name()), slot, value, partition.index(), partition.count());
        return true;
    }
}
