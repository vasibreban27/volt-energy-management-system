package ro.utcn.ds.simulator.device;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DeviceRegistry {
    private record State(long eventId, boolean active) {}

    private final ConcurrentHashMap<UUID, State> devices = new ConcurrentHashMap<>();

    public void apply(UUID deviceId, long eventId, boolean active) {
        devices.compute(deviceId, (id, current) ->
                current != null && current.eventId() > eventId
                        ? current : new State(eventId, active));
    }

    public List<UUID> activeIds() {
        return devices.entrySet().stream()
                .filter(entry -> entry.getValue().active())
                .map(java.util.Map.Entry::getKey)
                .toList();
    }
}
