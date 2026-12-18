package ro.utcn.ds.deviceservice.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import ro.utcn.ds.deviceservice.config.SecurityConfig;
import ro.utcn.ds.deviceservice.config.JwtConfig;
import ro.utcn.ds.deviceservice.security.SecuritySupport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.utcn.ds.deviceservice.dto.request.AssignDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.CreateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.request.UpdateDeviceRequest;
import ro.utcn.ds.deviceservice.dto.response.DeviceResponse;
import ro.utcn.ds.deviceservice.dto.response.PageResponse;
import ro.utcn.ds.deviceservice.exception.BusinessException;
import ro.utcn.ds.deviceservice.exception.ErrorMessages;
import ro.utcn.ds.deviceservice.exception.GlobalExceptionHandler;
import ro.utcn.ds.deviceservice.service.DeviceService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = DeviceController.class,
        properties = {
                "server.port=0",
                "management.otlp.metrics.export.enabled=false",
                "app.environment=test",
                "app.logging.file-path=target/test-logs",
                "app.logging.archive-path=target/test-logs/archive",
                "app.logging.file-name=device-service-test.log"
        }
)
@ActiveProfiles("test")
@Import({GlobalExceptionHandler.class, DeviceControllerTest.PaginationConfiguration.class, SecurityConfig.class, JwtConfig.class, SecuritySupport.class})
@WithMockUser(roles = "ADMIN")
class DeviceControllerTest {

    private static final UUID DEVICE_ID =
            UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID USER_ID =
            UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final String BASE_PATH = "/api/devices";
    private static final String VALID_BODY = """
            {
              "name": "Kitchen meter",
              "description": "Kitchen electricity meter",
              "address": "Cluj-Napoca",
              "maxConsumption": 12.500
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeviceService deviceService;

    @Test
    void createDeviceReturns201AndResponseBodyWithoutLocationHeader() throws Exception {
        given(deviceService.createDevice(any(CreateDeviceRequest.class)))
                .willReturn(response(null));

        mockMvc.perform(post(BASE_PATH).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.id").value(DEVICE_ID.toString()))
                .andExpect(jsonPath("$.name").value("Kitchen meter"))
                .andExpect(jsonPath("$.maxConsumption").value(12.5))
                .andExpect(jsonPath("$.userId").value(nullValue()));

        ArgumentCaptor<CreateDeviceRequest> captor =
                ArgumentCaptor.forClass(CreateDeviceRequest.class);
        verify(deviceService).createDevice(captor.capture());
        assertThat(captor.getValue().maxConsumption())
                .isEqualByComparingTo("12.500");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidDeviceBodies")
    void createDeviceRejectsInvalidFieldsBeforeCallingService(
            String scenario,
            String body,
            String field
    ) throws Exception {
        mockMvc.perform(post(BASE_PATH).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors." + field).exists());

        verifyNoInteractions(deviceService);
    }

    @Test
    void createDeviceRejectsMalformedJson() throws Exception {
        mockMvc.perform(post(BASE_PATH).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(deviceService);
    }

    @Test
    void createDeviceRejectsUnsupportedContentType() throws Exception {
        mockMvc.perform(post(BASE_PATH).with(csrf())
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(VALID_BODY))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415));

        verifyNoInteractions(deviceService);
    }

    @Test
    void getDeviceReturnsExistingDevice() throws Exception {
        given(deviceService.getDevice(DEVICE_ID)).willReturn(response(USER_ID));

        mockMvc.perform(get(BASE_PATH + "/{id}", DEVICE_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(DEVICE_ID.toString()))
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()));
    }

    @Test
    void getDeviceReturns404UsingGlobalExceptionHandler() throws Exception {
        given(deviceService.getDevice(DEVICE_ID)).willThrow(
                new BusinessException(ErrorMessages.DEVICE_NOT_FOUND, HttpStatus.NOT_FOUND)
        );

        mockMvc.perform(get(BASE_PATH + "/{id}", DEVICE_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(ErrorMessages.DEVICE_NOT_FOUND))
                .andExpect(jsonPath("$.path").value(BASE_PATH + "/" + DEVICE_ID));
    }

    @Test
    void getDeviceRejectsInvalidUuidBeforeCallingService() throws Exception {
        mockMvc.perform(get(BASE_PATH + "/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(deviceService);
    }

    @Test
    void getDevicesWithoutUserIdUsesDefaultPagination() throws Exception {
        given(deviceService.getDevices(isNull(), isNull(), any(Pageable.class)))
                .willReturn(new PageResponse<>(List.of(response(null)), 0, 20, 1, 1));

        mockMvc.perform(get(BASE_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(DEVICE_ID.toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(deviceService).getDevices(isNull(), isNull(), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(20);
        assertThat(captor.getValue().getSort().getOrderFor("name"))
                .isEqualTo(Sort.Order.asc("name"));
    }

    @Test
    void getDevicesBindsUserFilterPageAndSort() throws Exception {
        given(deviceService.getDevices(eq(USER_ID), isNull(), any(Pageable.class)))
                .willReturn(new PageResponse<>(List.of(response(USER_ID)), 1, 2, 3, 2));

        mockMvc.perform(get(BASE_PATH)
                        .param("userId", USER_ID.toString())
                        .param("page", "1")
                        .param("size", "2")
                        .param("sort", "maxConsumption,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(USER_ID.toString()));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(deviceService).getDevices(eq(USER_ID), isNull(), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(captor.getValue().getPageSize()).isEqualTo(2);
        assertThat(captor.getValue().getSort().getOrderFor("maxConsumption"))
                .isEqualTo(Sort.Order.desc("maxConsumption"));
    }

    @Test
    void getDevicesRejectsInvalidUserUuid() throws Exception {
        mockMvc.perform(get(BASE_PATH).param("userId", "invalid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(deviceService);
    }

    @Test
    void updateDeviceReturnsUpdatedDevice() throws Exception {
        given(deviceService.updateDevice(eq(DEVICE_ID), any(UpdateDeviceRequest.class)))
                .willReturn(response(USER_ID));

        mockMvc.perform(put(BASE_PATH + "/{id}", DEVICE_ID).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()));

        verify(deviceService).updateDevice(
                eq(DEVICE_ID), any(UpdateDeviceRequest.class)
        );
    }

    @Test
    void updateDeviceRejectsNonPositiveConsumption() throws Exception {
        mockMvc.perform(put(BASE_PATH + "/{id}", DEVICE_ID).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Meter\",\"maxConsumption\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.maxConsumption").exists());

        verifyNoInteractions(deviceService);
    }

    @Test
    void deleteDeviceReturns204WithEmptyBody() throws Exception {
        mockMvc.perform(delete(BASE_PATH + "/{id}", DEVICE_ID).with(csrf()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(deviceService).deleteDevice(DEVICE_ID);
    }

    @Test
    void assignDeviceBindsUserIdAndReturnsAssignment() throws Exception {
        AssignDeviceRequest request = new AssignDeviceRequest(USER_ID);
        given(deviceService.assignDevice(DEVICE_ID, request))
                .willReturn(response(USER_ID));

        mockMvc.perform(put(BASE_PATH + "/{id}/user", DEVICE_ID).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()));

        verify(deviceService).assignDevice(DEVICE_ID, request);
    }

    @Test
    void assignDeviceRejectsMissingUserIdWithoutRemovingAssignment() throws Exception {
        mockMvc.perform(put(BASE_PATH + "/{id}/user", DEVICE_ID).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.userId").exists());

        verifyNoInteractions(deviceService);
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"NOT_FOUND", "SERVICE_UNAVAILABLE"})
    void assignDevicePreservesBusinessErrorStatus(HttpStatus errorStatus) throws Exception {
        String message = errorStatus == HttpStatus.NOT_FOUND
                ? ErrorMessages.USER_NOT_FOUND
                : ErrorMessages.USER_SERVICE_UNAVAILABLE;
        given(deviceService.assignDevice(eq(DEVICE_ID), any(AssignDeviceRequest.class)))
                .willThrow(new BusinessException(message, errorStatus));

        mockMvc.perform(put(BASE_PATH + "/{id}/user", DEVICE_ID).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID + "\"}"))
                .andExpect(status().is(errorStatus.value()))
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void unassignDeviceReturnsDeviceWithoutUser() throws Exception {
        given(deviceService.unassignDevice(DEVICE_ID)).willReturn(response(null));

        mockMvc.perform(delete(BASE_PATH + "/{id}/user", DEVICE_ID).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(DEVICE_ID.toString()))
                .andExpect(jsonPath("$.userId").value(nullValue()));

        verify(deviceService).unassignDevice(DEVICE_ID);
    }

    private static Stream<Arguments> invalidDeviceBodies() {
        return Stream.of(
                Arguments.of("blank name", "{\"name\":\" \",\"maxConsumption\":1}", "name"),
                Arguments.of("missing name", "{\"maxConsumption\":1}", "name"),
                Arguments.of("name too long", "{\"name\":\"" + "a".repeat(101)
                        + "\",\"maxConsumption\":1}", "name"),
                Arguments.of("missing consumption", "{\"name\":\"Meter\"}", "maxConsumption"),
                Arguments.of("zero consumption", "{\"name\":\"Meter\",\"maxConsumption\":0}", "maxConsumption"),
                Arguments.of("negative consumption", "{\"name\":\"Meter\",\"maxConsumption\":-1}", "maxConsumption"),
                Arguments.of("too many decimal places", "{\"name\":\"Meter\",\"maxConsumption\":1.2345}", "maxConsumption"),
                Arguments.of("too many integer digits", "{\"name\":\"Meter\",\"maxConsumption\":1000000000}", "maxConsumption")
        );
    }

    private DeviceResponse response(UUID userId) {
        Instant timestamp = Instant.parse("2026-10-17T10:00:00Z");
        return new DeviceResponse(
                DEVICE_ID, "Kitchen meter", "Kitchen electricity meter", "Cluj-Napoca",
                new BigDecimal("12.500"), userId, timestamp, timestamp
        );
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableSpringDataWebSupport
    static class PaginationConfiguration {
    }
}
