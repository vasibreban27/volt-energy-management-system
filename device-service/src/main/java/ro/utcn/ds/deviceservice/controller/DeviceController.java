package ro.utcn.ds.deviceservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import ro.utcn.ds.deviceservice.api.DeviceApi;
import ro.utcn.ds.deviceservice.dto.request.AssignDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.CreateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.UpdateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.response.DeviceResponse;
import ro.utcn.ds.deviceservice.dto.response.PageResponse;
import ro.utcn.ds.deviceservice.service.DeviceService;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class DeviceController implements DeviceApi {

    private final DeviceService deviceService;

    @Override
    public ResponseEntity<DeviceResponse> createDevice(CreateDeviceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(deviceService.createDevice(request));
    }

    @Override
    public ResponseEntity<PageResponse<DeviceResponse>> getDevices(
            UUID userId,
            Pageable pageable
    ) {
        return ResponseEntity.ok(deviceService.getDevices(userId, pageable));
    }

    @Override
    public ResponseEntity<DeviceResponse> getDevice(UUID id) {
        return ResponseEntity.ok(deviceService.getDevice(id));
    }

    @Override
    public ResponseEntity<DeviceResponse> updateDevice(
            UUID id,
            UpdateDeviceRequest request
    ) {
        return ResponseEntity.ok(deviceService.updateDevice(id, request));
    }

    @Override
    public ResponseEntity<Void> deleteDevice(UUID id) {
        deviceService.deleteDevice(id);

        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<DeviceResponse> assignDevice(
            UUID id,
            AssignDeviceRequest request
    ) {
        return ResponseEntity.ok(deviceService.assignDevice(id, request));
    }

    @Override
    public ResponseEntity<DeviceResponse> unassignDevice(UUID id) {
        return ResponseEntity.ok(deviceService.unassignDevice(id));
    }
}