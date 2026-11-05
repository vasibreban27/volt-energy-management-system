package ro.utcn.ds.deviceservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.deviceservice.domain.DeviceOwner;
import ro.utcn.ds.deviceservice.exception.BusinessException;
import ro.utcn.ds.deviceservice.repository.DeviceOwnerRepository;
import ro.utcn.ds.deviceservice.repository.DeviceRepository;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class DeviceOwnershipService {
    private final DeviceOwnerRepository owners;
    private final DeviceRepository devices;

    public void requireAssignable(UUID userId) {
        if (lockOwner(userId).isDeleted()) {
            throw new BusinessException("User deletion is in progress or already completed.", HttpStatus.CONFLICT);
        }
    }

    public void releaseDeletedUser(UUID userId) {
        // The same lock serializes new assignments and cleanup for this owner.
        lockOwner(userId).setDeleted(true);
        devices.unassignAllByUserId(userId, Instant.now());
    }

    private DeviceOwner lockOwner(UUID userId) {
        owners.createIfAbsent(userId);
        return owners.findByIdForUpdate(userId).orElseThrow();
    }
}
