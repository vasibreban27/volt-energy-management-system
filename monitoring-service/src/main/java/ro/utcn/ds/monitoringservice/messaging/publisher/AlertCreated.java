package ro.utcn.ds.monitoringservice.messaging.publisher;

import java.time.Instant;
import java.util.UUID;

public record AlertCreated(UUID deviceId, Instant hourStart) {}
