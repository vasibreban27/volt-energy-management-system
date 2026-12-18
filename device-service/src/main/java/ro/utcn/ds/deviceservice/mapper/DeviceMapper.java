package ro.utcn.ds.deviceservice.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import ro.utcn.ds.deviceservice.domain.Device;
import ro.utcn.ds.deviceservice.dto.request.CreateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.UpdateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.response.DeviceResponse;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface DeviceMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Device toEntity(CreateDeviceRequest request);

    DeviceResponse toResponse(Device device);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(
            UpdateDeviceRequest request,
            @MappingTarget Device device
    );
}