package ro.utcn.ds.deviceservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ro.utcn.ds.deviceservice.domain.DeviceOwner;

import java.util.Optional;
import java.util.UUID;

public interface DeviceOwnerRepository extends JpaRepository<DeviceOwner, UUID> {
    @Modifying
    @Query(value = "INSERT INTO device_owners (user_id, deleted) VALUES (:id, false) ON CONFLICT DO NOTHING", nativeQuery = true)
    void createIfAbsent(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select owner from DeviceOwner owner where owner.userId = :id")
    Optional<DeviceOwner> findByIdForUpdate(@Param("id") UUID id);
}
