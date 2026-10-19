package ro.utcn.ds.deviceservice.service.implementation;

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
import ro.utcn.ds.deviceservice.repository.DeviceRepository;
import ro.utcn.ds.deviceservice.service.DeviceService;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DeviceServiceImpl implements DeviceService {

    private final DeviceRepository deviceRepository;
    private final DeviceMapper deviceMapper;
    private final UserServiceClient userServiceClient;

    @Override
    @Transactional
    public DeviceResponse createDevice(CreateDeviceRequest request) {
        Device device = deviceMapper.toEntity(request);
        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    @Override
    public DeviceResponse getDevice(UUID id) {
        return deviceMapper.toResponse(findDevice(id));
    }

    @Override
    public PageResponse<DeviceResponse> getDevices(
            UUID userId,
            Pageable pageable
    ) {
        Page<Device> devices = userId == null
                ? deviceRepository.findAll(pageable)
                : deviceRepository.findAllByUserId(userId, pageable);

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
        Device device = findDevice(id);
        deviceMapper.updateEntity(request, device);

        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    @Override
    @Transactional
    public void deleteDevice(UUID id) {
        Device device = findDevice(id);
        deviceRepository.delete(device);
    }

    @Override
    @Transactional
    public DeviceResponse assignDevice(
            UUID id,
            AssignDeviceRequest request
    ) {
        Device device = findDevice(id);

        userServiceClient.validateUserExists(request.userId());

        device.setUserId(request.userId());
        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    @Override
    @Transactional
    public DeviceResponse unassignDevice(UUID id) {
        Device device = findDevice(id);

        if (device.getUserId() == null) {
            return deviceMapper.toResponse(device);
        }

        device.setUserId(null);
        Device savedDevice = deviceRepository.saveAndFlush(device);

        return deviceMapper.toResponse(savedDevice);
    }

    private Device findDevice(UUID id) {
        return deviceRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorMessages.DEVICE_NOT_FOUND,
                        HttpStatus.NOT_FOUND
                ));
    }
}