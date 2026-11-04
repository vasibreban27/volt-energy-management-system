package ro.utcn.ds.deviceservice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import ro.utcn.ds.deviceservice.dto.request.AssignDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.CreateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.UpdateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.response.DeviceResponse;
import ro.utcn.ds.deviceservice.dto.response.PageResponse;

import java.util.UUID;

@Tag(name = "Devices", description = "Device management and user assignment operations")
@RequestMapping("/api/devices")
public interface DeviceApi {

    @Operation(
            summary = "Create a device",
            description = """
                    Creates a device without a user assignment.
                    Name and maximum consumption are required.
                    Maximum consumption must be positive.
                    The ID and audit timestamps are generated automatically.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Device created successfully"),
            @ApiResponse(responseCode = "400", description = "Malformed request body or invalid device fields"),
            @ApiResponse(responseCode = "409", description = "Device data violates a database constraint"),
            @ApiResponse(responseCode = "415", description = "Unsupported request content type"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while creating the device")
    })
    @PostMapping
    ResponseEntity<DeviceResponse> createDevice(
            @Valid @RequestBody CreateDeviceRequest request
    );

    @Operation(
            summary = "List devices",
            description = """
                    Returns a paginated list of devices.
                    When userId is supplied, returns only devices assigned to that user.
                    An empty page is returned when no devices match the filter.
                    Page numbering starts at 0.
                    Default page size is 20; maximum page size is 100.
                    Default sorting is name ascending, then ID ascending.
                    Sort properties must match device entity fields,
                    such as name, maxConsumption or createdAt.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Devices retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid user UUID or unsupported sort property"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while retrieving devices")
    })
    @GetMapping
    ResponseEntity<PageResponse<DeviceResponse>> getDevices(
            @Parameter(description = "Optional user UUID used to filter assigned devices")
            @RequestParam(name = "userId", required = false) UUID userId,

            @Parameter(description = "Case-insensitive search by name, description or address; maximum 100 characters")
            @RequestParam(name = "search", required = false) String search,

            @ParameterObject
            @PageableDefault(size = 20, sort = {"name", "id"})
            Pageable pageable
    );

    @Operation(
            summary = "Get a device",
            description = "Returns the device identified by the supplied UUID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Device ID is not a valid UUID"),
            @ApiResponse(responseCode = "404", description = "No device exists with the supplied ID"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while retrieving the device")
    })
    @GetMapping("/{id}")
    ResponseEntity<DeviceResponse> getDevice(
            @Parameter(description = "Device UUID", required = true)
            @PathVariable("id") UUID id
    );

    @Operation(
            summary = "Update a device",
            description = """
                    Replaces the editable device details.
                    Name and maximum consumption must be supplied.
                    Description and address are cleared when omitted or set to null.
                    The ID, creation timestamp and user assignment remain unchanged.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid UUID, malformed body or invalid device fields"),
            @ApiResponse(responseCode = "404", description = "The device to update does not exist"),
            @ApiResponse(responseCode = "409", description = "Device data violates a database constraint"),
            @ApiResponse(responseCode = "415", description = "Unsupported request content type"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while updating the device")
    })
    @PutMapping("/{id}")
    ResponseEntity<DeviceResponse> updateDevice(
            @Parameter(description = "Device UUID", required = true)
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateDeviceRequest request
    );

    @Operation(
            summary = "Delete a device",
            description = "Deletes the device identified by the supplied UUID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Device deleted successfully"),
            @ApiResponse(responseCode = "400", description = "Device ID is not a valid UUID"),
            @ApiResponse(responseCode = "404", description = "The device to delete does not exist"),
            @ApiResponse(responseCode = "409", description = "A database constraint prevents deleting the device"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while deleting the device")
    })
    @DeleteMapping("/{id}")
    ResponseEntity<Void> deleteDevice(
            @Parameter(description = "Device UUID", required = true)
            @PathVariable("id") UUID id
    );

    @Operation(
            summary = "Assign a device to a user",
            description = """
                    Assigns the device to the supplied user.
                    Replaces the existing assignment when the device is already assigned.
                    User existence is verified through User Service before saving.
                    The assignment is not changed if verification fails.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device assigned successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid UUID, malformed body or missing user ID"),
            @ApiResponse(responseCode = "404", description = "The device or user does not exist"),
            @ApiResponse(responseCode = "409", description = "Assignment violates a database constraint"),
            @ApiResponse(responseCode = "415", description = "Unsupported request content type"),
            @ApiResponse(responseCode = "503", description = "User Service cannot complete the verification"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while assigning the device")
    })
    @PutMapping("/{id}/user")
    ResponseEntity<DeviceResponse> assignDevice(
            @Parameter(description = "Device UUID", required = true)
            @PathVariable("id") UUID id,
            @Valid @RequestBody AssignDeviceRequest request
    );

    @Operation(
            summary = "Remove a device assignment",
            description = """
                    Removes the user assignment without deleting the device.
                    An already unassigned device remains unassigned.
                    This operation does not require a call to User Service.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device is unassigned"),
            @ApiResponse(responseCode = "400", description = "Device ID is not a valid UUID"),
            @ApiResponse(responseCode = "404", description = "The device does not exist"),
            @ApiResponse(responseCode = "409", description = "A database constraint prevents changing the assignment"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while removing the assignment")
    })
    @DeleteMapping("/{id}/user")
    ResponseEntity<DeviceResponse> unassignDevice(
            @Parameter(description = "Device UUID", required = true)
            @PathVariable("id") UUID id
    );
}
