package ro.utcn.ds.deviceservice.service;

import org.springframework.data.domain.Pageable;
import ro.utcn.ds.deviceservice.dto.request.AssignDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.CreateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.UpdateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.response.DeviceResponse;
import ro.utcn.ds.deviceservice.dto.response.PageResponse;
import ro.utcn.ds.deviceservice.exception.BusinessException;

import java.util.UUID;

public interface DeviceService {

    /**
     * Creates an unassigned device.
     *
     * @param request the device details
     * @return the created device
     */
    DeviceResponse createDevice(CreateDeviceRequest request);

    /**
     * Retrieves a device by its identifier.
     *
     * @param id the identifier of the device
     * @return the requested device
     * @throws BusinessException if the device does not exist
     */
    DeviceResponse getDevice(UUID id);

    /**
     * Retrieves devices with pagination and optional filtering by user.
     *
     * @param userId the user filter, or null to retrieve all devices
     * @param pageable the pagination and sorting configuration
     * @return a page of matching devices
     */
    PageResponse<DeviceResponse> getDevices(UUID userId, String search, Pageable pageable);

    /**
     * Updates device details while preserving its user assignment.
     *
     * @param id the identifier of the device
     * @param request the replacement device details
     * @return the updated device
     * @throws BusinessException if the device does not exist
     */
    DeviceResponse updateDevice(UUID id, UpdateDeviceRequest request);

    /**
     * Deletes a device.
     *
     * @param id the identifier of the device
     * @throws BusinessException if the device does not exist
     */
    void deleteDevice(UUID id);

    /**
     * Assigns or reassigns a device after verifying the user through user-service.
     *
     * @param id the identifier of the device
     * @param request the user assignment details
     * @return the device with its updated assignment
     * @throws BusinessException if the device or user does not exist,
     *                           or user-service is unavailable
     */
    DeviceResponse assignDevice(UUID id, AssignDeviceRequest request);

    /**
     * Removes the user assignment from a device.
     * An already unassigned device remains unassigned.
     *
     * @param id the identifier of the device
     * @return the unassigned device
     * @throws BusinessException if the device does not exist
     */
    DeviceResponse unassignDevice(UUID id);
}
