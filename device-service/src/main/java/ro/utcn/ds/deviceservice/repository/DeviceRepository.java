package ro.utcn.ds.deviceservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import ro.utcn.ds.deviceservice.domain.Device;

import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    /**
     * Returns a page of devices assigned to the specified user.
     *
     * @param userId the identifier of the user
     * @param pageable the pagination and sorting configuration
     * @return the devices assigned to the user
     */
    Page<Device> findAllByUserId(UUID userId, Pageable pageable);
}