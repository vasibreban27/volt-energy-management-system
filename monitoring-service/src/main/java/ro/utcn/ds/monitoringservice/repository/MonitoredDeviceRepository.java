package ro.utcn.ds.monitoringservice.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ro.utcn.ds.monitoringservice.domain.MonitoredDevice;
import java.util.UUID;
public interface MonitoredDeviceRepository extends JpaRepository<MonitoredDevice, UUID> {}
