package ro.utcn.ds.simulator.device;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class SimulatorPartition {
    private final int index;
    private final int count;

    public SimulatorPartition(int index, int count) {
        this(index, count, 0);
    }

    @Autowired
    public SimulatorPartition(@Value("${simulator.instance.index:0}") int index,
                              @Value("${simulator.instance.count:1}") int count,
                              @Value("${simulator.instance.slot:0}") int slot) {
        // Docker Swarm numbers the replicas of a service 1..N ({{.Task.Slot}}); partitions are 0-based.
        if (slot > 0) index = slot - 1;
        if (count < 1 || index < 0 || index >= count) {
            throw new IllegalArgumentException("Simulator instance index must be in [0, count)");
        }
        this.index = index;
        this.count = count;
    }

    public boolean owns(UUID deviceId) {
        return Math.floorMod(deviceId.hashCode(), count) == index;
    }

    public String queueName() {
        return count == 1 ? "sync.simulator.devices" : "sync.simulator.devices." + index;
    }

    public int index() {
        return index;
    }

    public int count() {
        return count;
    }
}
