package ro.utcn.ds.simulator.device;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DeviceRegistry {
    public record ActiveDevice(UUID id, String name) {}
    private record State(long eventId, boolean active, String name) {}

    private final ConcurrentHashMap<UUID, State> devices = new ConcurrentHashMap<>();

    public void apply(UUID deviceId, long eventId, boolean active) {
        apply(deviceId, eventId, active, null);
    }

    public void apply(UUID deviceId, long eventId, boolean active, String name) {
        devices.compute(deviceId, (id, current) ->
                current != null && current.eventId() > eventId
                        ? current : new State(eventId, active, name));
    }

    public List<ActiveDevice> activeDevices() {
        return devices.entrySet().stream()
                .filter(entry -> entry.getValue().active())
                .map(entry -> new ActiveDevice(entry.getKey(), entry.getValue().name()))
                .toList();
    }

    public List<UUID> activeIds() {
        return activeDevices().stream().map(ActiveDevice::id).toList();
    }
}
