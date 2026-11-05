package ro.utcn.ds.deviceservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.time.Instant;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import ro.utcn.ds.deviceservice.domain.Device;

import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID>, JpaSpecificationExecutor<Device> {

    @Modifying
    @Query("update Device device set device.userId = null, device.updatedAt = :now where device.userId = :userId")
    int unassignAllByUserId(UUID userId, Instant now);

    // Serialize edits and assignment changes on the same device.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select device from Device device where device.id = :id")
    Optional<Device> findByIdForUpdate(UUID id);

    /**
     * Returns a page of devices assigned to the specified user.
     *
     * @param userId the identifier of the user
     * @param pageable the pagination and sorting configuration
     * @return the devices assigned to the user
     */
    Page<Device> findAllByUserId(UUID userId, Pageable pageable);
}
