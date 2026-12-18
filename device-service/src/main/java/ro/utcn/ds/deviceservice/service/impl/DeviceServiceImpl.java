package ro.utcn.ds.deviceservice.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.deviceservice.client.UserServiceClient;
import ro.utcn.ds.deviceservice.domain.Device;
import ro.utcn.ds.deviceservice.dto.request.AssignDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.CreateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.UpdateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.response.DeviceResponse;
import ro.utcn.ds.deviceservice.dto.response.PageResponse;
import ro.utcn.ds.deviceservice.exception.BusinessException;
import ro.utcn.ds.deviceservice.exception.ErrorMessages;
import ro.utcn.ds.deviceservice.mapper.DeviceMapper;
import ro.utcn.ds.deviceservice.messaging.UserSyncService;
import ro.utcn.ds.deviceservice.repository.DeviceRepository;
import ro.utcn.ds.deviceservice.repository.DeviceSpecifications;
import ro.utcn.ds.deviceservice.security.DeviceAccess;
import ro.utcn.ds.deviceservice.service.DeviceService;
import ro.utcn.ds.deviceservice.service.DeviceOwnershipService;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DeviceServiceImpl implements DeviceService {

    private final DeviceRepository deviceRepository;
    private final DeviceMapper deviceMapper;
    private final UserServiceClient userServiceClient;
    private final DeviceAccess deviceAccess;
    private final DeviceOwnershipService ownership;
    private final UserSyncService userSync;

    @Override
    @Transactional
    public DeviceResponse createDevice(CreateDeviceRequest request) {
        Device device = deviceMapper.toEntity(request);
        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    @Override
    public DeviceResponse getDevice(UUID id) {
        Device device = findDevice(id);
        deviceAccess.requireOwner(device);
        return deviceMapper.toResponse(device);
    }

    @Override
    public PageResponse<DeviceResponse> getDevices(
            UUID userId,
            String search,
            Pageable pageable
    ) {
        userId = deviceAccess.visibleUserId(userId);
        Page<Device> devices;
        if (search != null && !search.isBlank()) {
            devices = deviceRepository.findAll(DeviceSpecifications.matching(userId, search), pageable);
        } else {
            devices = userId == null
                    ? deviceRepository.findAll(pageable)
                    : deviceRepository.findAllByUserId(userId, pageable);
        }

        Page<DeviceResponse> responsePage =
                devices.map(deviceMapper::toResponse);

        return new PageResponse<>(
                responsePage.getContent(),
                responsePage.getNumber(),
                responsePage.getSize(),
                responsePage.getTotalElements(),
                responsePage.getTotalPages()
        );
    }

    @Override
    @Transactional
    public DeviceResponse updateDevice(
            UUID id,
            UpdateDeviceRequest request
    ) {
        Device device = findDeviceForUpdate(id);
        deviceAccess.requireOwner(device);
        // Clients may rename or describe their meter, but the alert threshold is set by an administrator.
        if (!deviceAccess.isAdmin() && (device.getMaxConsumption() == null
                || request.maxConsumption().compareTo(device.getMaxConsumption()) != 0)) {
            throw new BusinessException(ErrorMessages.THRESHOLD_ADMIN_ONLY, HttpStatus.FORBIDDEN);
        }
        deviceMapper.updateEntity(request, device);

        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    @Override
    @Transactional
    public void deleteDevice(UUID id) {
        Device device = findDeviceForUpdate(id);
        deviceRepository.delete(device);
    }

    @Override
    @Transactional
    public DeviceResponse assignDevice(
            UUID id,
            AssignDeviceRequest request
    ) {
        ownership.requireAssignable(request.userId());
        Device device = findDeviceForUpdate(id);
        if (!userSync.isKnownActive(request.userId())) {
            userServiceClient.validateUserExists(request.userId());
        }

        device.setUserId(request.userId());
        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    @Override
    @Transactional
    public DeviceResponse unassignDevice(UUID id) {
        Device device = findDeviceForUpdate(id);

        if (device.getUserId() == null) {
            return deviceMapper.toResponse(device);
        }

        device.setUserId(null);
        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    private Device findDeviceForUpdate(UUID id) {
        return deviceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorMessages.DEVICE_NOT_FOUND, HttpStatus.NOT_FOUND));
    }

    private Device findDevice(UUID id) {
        return deviceRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorMessages.DEVICE_NOT_FOUND,
                        HttpStatus.NOT_FOUND
                ));
    }
}
