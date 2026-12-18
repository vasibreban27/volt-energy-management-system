package ro.utcn.ds.loadbalancing.messaging;

import java.util.UUID;

/**
 * Assigns each device to one of {@code replicas} monitoring partitions with rendezvous
 * (highest-random-weight) hashing.
 *
 * <p>Unlike {@code hash % replicas}, changing the replica count from N to N+1 moves only
 * the devices that now score highest on the new partition (about 1/(N+1) of them); every
 * other device keeps its partition. Removing a partition moves only that partition's devices.
 */
public final class ReplicaSelector {

    private final int replicas;

    public ReplicaSelector(int replicas) {
        if (replicas < 1) throw new IllegalArgumentException("At least one monitoring replica is required");
        this.replicas = replicas;
    }

    public int replicas() { return replicas; }

    /** Returns the 1-based partition for the device. */
    public int select(UUID deviceId) {
        int best = 1;
        long bestScore = Long.MIN_VALUE;
        for (int replica = 1; replica <= replicas; replica++) {
            long score = score(deviceId, replica);
            if (score > bestScore) {
                bestScore = score;
                best = replica;
            }
        }
        return best;
    }

    private static long score(UUID deviceId, int replica) {
        long seed = deviceId.getMostSignificantBits() ^ Long.rotateLeft(deviceId.getLeastSignificantBits(), 31)
                ^ (replica * 0x9E3779B97F4A7C15L);
        return mix(seed);
    }

    /** SplitMix64 finalizer: a fast, well-distributed 64-bit mix. */
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
