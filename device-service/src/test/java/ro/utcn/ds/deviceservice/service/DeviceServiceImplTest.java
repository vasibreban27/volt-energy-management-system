package ro.utcn.ds.deviceservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import ro.utcn.ds.deviceservice.security.DeviceAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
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
import ro.utcn.ds.deviceservice.service.implementation.DeviceServiceImpl;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class DeviceServiceImplTest {

    private static final UUID DEVICE_ID =
            UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID USER_ID =
            UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID OTHER_USER_ID =
            UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final Instant CREATED_AT = Instant.parse("2026-10-17T10:00:00Z");

    @Mock
    private DeviceRepository deviceRepository;

    @Mock
    private UserServiceClient userServiceClient;

    @Mock private DeviceOwnershipService ownership;
    @Mock private ro.utcn.ds.deviceservice.messaging.UserSyncService userSync;

    private DeviceServiceImpl deviceService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                USER_ID.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        // Exercise the real generated mapper, not a mocked mapping result.
        DeviceMapper mapper = Mappers.getMapper(DeviceMapper.class);
        deviceService = new DeviceServiceImpl(
                deviceRepository, mapper, userServiceClient, new DeviceAccess(), ownership, userSync
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createDeviceSavesDetailsWithoutUserAssignment() {
        CreateDeviceRequest request = new CreateDeviceRequest(
                "Kitchen meter", "Kitchen electricity meter", "Cluj-Napoca",
                new BigDecimal("12.500")
        );
        given(deviceRepository.saveAndFlush(any(Device.class)))
                .willAnswer(invocation -> {
                    Device device = invocation.getArgument(0);
                    device.setId(DEVICE_ID);
                    return device;
                });

        DeviceResponse response = deviceService.createDevice(request);

        ArgumentCaptor<Device> captor = ArgumentCaptor.forClass(Device.class);
        verify(deviceRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getUserId()).isNull();
        assertThat(captor.getValue().getName()).isEqualTo("Kitchen meter");
        assertThat(response.id()).isEqualTo(DEVICE_ID);
        assertThat(response.description()).isEqualTo(request.description());
        assertThat(response.address()).isEqualTo(request.address());
        assertThat(response.maxConsumption()).isEqualByComparingTo("12.500");
        assertThat(response.userId()).isNull();
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void getDeviceReturnsExistingDevice() {
        given(deviceRepository.findById(DEVICE_ID))
                .willReturn(Optional.of(device(USER_ID)));

        DeviceResponse response = deviceService.getDevice(DEVICE_ID);

        assertThat(response.id()).isEqualTo(DEVICE_ID);
        assertThat(response.userId()).isEqualTo(USER_ID);
        assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void getDeviceRejectsMissingDevice() {
        given(deviceRepository.findById(DEVICE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> deviceService.getDevice(DEVICE_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(exception.getMessage())
                            .isEqualTo(ErrorMessages.DEVICE_NOT_FOUND);
                });
    }

    @Test
    void getDevicesWithoutUserFilterReturnsAllDevicesWithPageMetadata() {
        Pageable pageable = PageRequest.of(0, 20);
        given(deviceRepository.findAll(pageable))
                .willReturn(new PageImpl<>(List.of(device(null)), pageable, 1));

        PageResponse<DeviceResponse> response =
                deviceService.getDevices(null, null, pageable);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().id()).isEqualTo(DEVICE_ID);
        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(20);
        assertThat(response.totalElements()).isEqualTo(1);
        assertThat(response.totalPages()).isEqualTo(1);
        verify(deviceRepository, never())
                .findAllByUserId(any(UUID.class), any(Pageable.class));
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void getDevicesWithUserFilterUsesAssignmentQuery() {
        Pageable pageable = PageRequest.of(0, 20);
        given(deviceRepository.findAllByUserId(USER_ID, pageable))
                .willReturn(new PageImpl<>(List.of(device(USER_ID)), pageable, 1));

        PageResponse<DeviceResponse> response =
                deviceService.getDevices(USER_ID, null, pageable);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().userId()).isEqualTo(USER_ID);
        verify(deviceRepository, never()).findAll(any(Pageable.class));
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void getDevicesReturnsEmptyPageWhenNoAssignmentMatches() {
        Pageable pageable = PageRequest.of(0, 20);
        given(deviceRepository.findAllByUserId(USER_ID, pageable))
                .willReturn(Page.empty(pageable));

        PageResponse<DeviceResponse> response =
                deviceService.getDevices(USER_ID, null, pageable);

        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void updateDeviceChangesDetailsAndPreservesIdentityAuditAndAssignment() {
        Device existingDevice = device(USER_ID);
        UpdateDeviceRequest request = new UpdateDeviceRequest(
                "Updated meter", null, null, new BigDecimal("25.750")
        );
        given(deviceRepository.findByIdForUpdate(DEVICE_ID))
                .willReturn(Optional.of(existingDevice));
        given(deviceRepository.saveAndFlush(existingDevice))
                .willReturn(existingDevice);

        DeviceResponse response = deviceService.updateDevice(DEVICE_ID, request);

        assertThat(response.name()).isEqualTo("Updated meter");
        assertThat(response.description()).isNull();
        assertThat(response.address()).isNull();
        assertThat(response.maxConsumption()).isEqualByComparingTo("25.750");
        assertThat(response.id()).isEqualTo(DEVICE_ID);
        assertThat(response.userId()).isEqualTo(USER_ID);
        assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void deleteDeviceRemovesExistingDevice() {
        Device existingDevice = device(USER_ID);
        given(deviceRepository.findByIdForUpdate(DEVICE_ID))
                .willReturn(Optional.of(existingDevice));

        deviceService.deleteDevice(DEVICE_ID);

        verify(deviceRepository).delete(existingDevice);
        verifyNoInteractions(userServiceClient);
    }

    @ParameterizedTest
    @ValueSource(strings = {"update", "delete", "assign", "unassign"})
    void writeOperationsRejectMissingDeviceWithoutCallingUserService(String operation) {
        given(deviceRepository.findByIdForUpdate(DEVICE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> {
            switch (operation) {
                case "update" -> deviceService.updateDevice(
                        DEVICE_ID,
                        new UpdateDeviceRequest("Meter", null, null, BigDecimal.ONE)
                );
                case "delete" -> deviceService.deleteDevice(DEVICE_ID);
                case "assign" -> deviceService.assignDevice(
                        DEVICE_ID, new AssignDeviceRequest(USER_ID)
                );
                case "unassign" -> deviceService.unassignDevice(DEVICE_ID);
                default -> throw new IllegalArgumentException(operation);
            }
        }).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(exception.getMessage()).isEqualTo(ErrorMessages.DEVICE_NOT_FOUND);
        });

        verify(deviceRepository, never()).saveAndFlush(any(Device.class));
        verify(deviceRepository, never()).delete(any(Device.class));
        verifyNoInteractions(userServiceClient);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"33333333-3333-4333-8333-333333333333"})
    void assignDeviceSupportsInitialAssignmentAndReassignment(String previousUserId) {
        Device existingDevice = device(
                previousUserId == null ? null : UUID.fromString(previousUserId)
        );
        given(deviceRepository.findByIdForUpdate(DEVICE_ID))
                .willReturn(Optional.of(existingDevice));
        given(deviceRepository.saveAndFlush(existingDevice))
                .willReturn(existingDevice);

        DeviceResponse response = deviceService.assignDevice(
                DEVICE_ID, new AssignDeviceRequest(USER_ID)
        );

        verify(userServiceClient).validateUserExists(USER_ID);
        assertThat(response.userId()).isEqualTo(USER_ID);
        verify(deviceRepository).saveAndFlush(existingDevice);
    }

    @Test
    void assignKnownUserWithoutHttpLookup() {
        Device existingDevice = device(null);
        given(deviceRepository.findByIdForUpdate(DEVICE_ID)).willReturn(Optional.of(existingDevice));
        given(deviceRepository.saveAndFlush(existingDevice)).willReturn(existingDevice);
        given(userSync.isKnownActive(USER_ID)).willReturn(true);

        DeviceResponse response = deviceService.assignDevice(DEVICE_ID, new AssignDeviceRequest(USER_ID));

        assertThat(response.userId()).isEqualTo(USER_ID);
        verifyNoInteractions(userServiceClient);
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"NOT_FOUND", "SERVICE_UNAVAILABLE"})
    void failedUserVerificationPreservesExistingAssignment(HttpStatus status) {
        Device existingDevice = device(OTHER_USER_ID);
        String message = status == HttpStatus.NOT_FOUND
                ? ErrorMessages.USER_NOT_FOUND
                : ErrorMessages.USER_SERVICE_UNAVAILABLE;
        given(deviceRepository.findByIdForUpdate(DEVICE_ID))
                .willReturn(Optional.of(existingDevice));
        doThrow(new BusinessException(message, status))
                .when(userServiceClient).validateUserExists(USER_ID);

        assertThatThrownBy(() -> deviceService.assignDevice(
                DEVICE_ID, new AssignDeviceRequest(USER_ID)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getStatus()).isEqualTo(status);
            assertThat(exception.getMessage()).isEqualTo(message);
        });

        assertThat(existingDevice.getUserId()).isEqualTo(OTHER_USER_ID);
        verify(deviceRepository, never()).saveAndFlush(any(Device.class));
    }

    @Test
    void unassignDeviceClearsAssignmentWithoutCallingUserService() {
        Device existingDevice = device(USER_ID);
        given(deviceRepository.findByIdForUpdate(DEVICE_ID))
                .willReturn(Optional.of(existingDevice));
        given(deviceRepository.saveAndFlush(existingDevice))
                .willReturn(existingDevice);

        DeviceResponse response = deviceService.unassignDevice(DEVICE_ID);

        assertThat(response.userId()).isNull();
        verify(deviceRepository).saveAndFlush(existingDevice);
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void unassignDeviceAlreadyUnassignedDoesNotWriteAgain() {
        given(deviceRepository.findByIdForUpdate(DEVICE_ID))
                .willReturn(Optional.of(device(null)));

        DeviceResponse response = deviceService.unassignDevice(DEVICE_ID);

        assertThat(response.userId()).isNull();
        verify(deviceRepository, never()).saveAndFlush(any(Device.class));
        verifyNoInteractions(userServiceClient);
    }

    private Device device(UUID userId) {
        Device device = new Device();
        device.setId(DEVICE_ID);
        device.setName("Kitchen meter");
        device.setDescription("Kitchen electricity meter");
        device.setAddress("Cluj-Napoca");
        device.setMaxConsumption(new BigDecimal("12.500"));
        device.setUserId(userId);
        device.setCreatedAt(CREATED_AT);
        device.setUpdatedAt(CREATED_AT);
        return device;
    }
}
