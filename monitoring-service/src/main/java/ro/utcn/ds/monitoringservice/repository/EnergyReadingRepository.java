package ro.utcn.ds.monitoringservice.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ro.utcn.ds.monitoringservice.domain.EnergyReading;
import java.util.UUID;
public interface EnergyReadingRepository extends JpaRepository<EnergyReading, UUID> {
}
