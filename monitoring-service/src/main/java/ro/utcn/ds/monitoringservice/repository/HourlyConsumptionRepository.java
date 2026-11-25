package ro.utcn.ds.monitoringservice.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ro.utcn.ds.monitoringservice.domain.HourlyConsumption;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
public interface HourlyConsumptionRepository extends JpaRepository<HourlyConsumption, UUID> {
    List<HourlyConsumption> findByDevice_IdAndHourStartGreaterThanEqualAndHourStartLessThanOrderByHourStartAsc(
            UUID deviceId, Instant from, Instant to);
}
