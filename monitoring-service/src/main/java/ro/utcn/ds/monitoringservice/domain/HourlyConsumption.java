package ro.utcn.ds.monitoringservice.domain;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hourly_consumption")
@Getter
@Setter
public class HourlyConsumption {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private MonitoredDevice device;

    @Column(name = "hour_start", nullable = false)
    private Instant hourStart;

    @Column(name = "energy_kwh", nullable = false, precision = 16, scale = 6)
    private BigDecimal energyKwh;
}
