package ro.utcn.ds.monitoringservice.domain;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "energy_readings")
@Getter
@Setter
public class EnergyReading {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private MonitoredDevice device;

    @Column(name = "measured_at", nullable = false)
    private Instant measuredAt;

    @Column(name = "energy_kwh", nullable = false, precision = 14, scale = 6)
    private BigDecimal energyKwh;
}
