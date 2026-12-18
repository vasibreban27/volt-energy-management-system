package ro.utcn.ds.monitoringservice.domain;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "monitored_devices")
@Getter
@Setter
public class MonitoredDevice {
    @Id
    private UUID id; // Same UUID as in device-service

    @Column(length = 100)
    private String name;

    @Column(name = "max_consumption", precision = 12, scale = 3)
    private BigDecimal maxConsumption;

    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "last_event_id", nullable = false)
    private long lastEventId;
}
