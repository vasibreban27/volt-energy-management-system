package ro.utcn.ds.loadbalancing.messaging;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReplicaSelectorTest {
    private static final int DEVICES = 3000;

    private static UUID device(int i) {
        return UUID.nameUUIDFromBytes(("device-" + i).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void spreadsDevicesEvenlyAcrossPartitions() {
        var selector = new ReplicaSelector(3);
        int[] counts = new int[4];
        for (int i = 0; i < DEVICES; i++) counts[selector.select(device(i))]++;
        for (int partition = 1; partition <= 3; partition++) {
            assertTrue(counts[partition] > DEVICES / 3 * 0.85, "partition " + partition + " got " + counts[partition]);
        }
    }

    @Test
    void addingAPartitionOnlyMovesDevicesToTheNewPartition() {
        var three = new ReplicaSelector(3);
        var four = new ReplicaSelector(4);
        int moved = 0;
        for (int i = 0; i < DEVICES; i++) {
            int before = three.select(device(i));
            int after = four.select(device(i));
            if (before != after) {
                assertEquals(4, after, "a device may only move to the new partition");
                moved++;
            }
        }
        // About a quarter of the devices move; modulo hashing would move about three quarters.
        assertTrue(moved > DEVICES * 0.18 && moved < DEVICES * 0.32, "moved " + moved);
    }

    @Test
    void rejectsAnEmptyPartitionSet() {
        assertThrows(IllegalArgumentException.class, () -> new ReplicaSelector(0));
    }
}
