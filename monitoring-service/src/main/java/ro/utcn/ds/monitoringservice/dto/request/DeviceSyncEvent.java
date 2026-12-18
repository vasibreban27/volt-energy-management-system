package ro.utcn.ds.monitoringservice.dto.request;
import java.math.BigDecimal;
import java.util.UUID;
public record DeviceSyncEvent(String eventType, UUID deviceId, String name,
                              BigDecimal maxConsumption, UUID userId, Long eventId) {}
