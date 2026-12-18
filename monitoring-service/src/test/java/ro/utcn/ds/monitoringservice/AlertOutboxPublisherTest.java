package ro.utcn.ds.monitoringservice;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import ro.utcn.ds.monitoringservice.messaging.publisher.AlertOutboxPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AlertOutboxPublisherTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final JsonMapper mapper = new JsonMapper();
    private final UUID alertId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    void publishesAfterConfirmAndMarksOutboxRow() throws Exception {
        stubPendingRow();
        doAnswer(invocation -> {
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(eq("alerts.exchange"), eq("overconsumption"), anyString(),
                any(CorrelationData.class));

        new AlertOutboxPublisher(jdbc, rabbit, mapper).publishPending();

        var json = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(rabbit).convertAndSend(eq("alerts.exchange"), eq("overconsumption"), json.capture(),
                any(CorrelationData.class));
        var event = mapper.readTree(json.getValue());
        assertEquals("OVERCONSUMPTION", event.get("type").asText());
        assertEquals(alertId.toString(), event.get("id").asText());
        assertEquals(userId.toString(), event.get("userId").asText());
        assertEquals(0, new BigDecimal("0.60").compareTo(
                new BigDecimal(event.get("energyKwh").asText())));
        verify(jdbc).update(contains("SET published_at"), eq(alertId));
    }

    @Test
    void failedConfirmLeavesAlertUnpublishedForRetry() throws Exception {
        stubPendingRow();
        doAnswer(invocation -> {
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(false, "broker unavailable"));
            return null;
        }).when(rabbit).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));

        // The failure stops the batch without throwing, so alerts confirmed earlier stay committed.
        assertDoesNotThrow(() -> new AlertOutboxPublisher(jdbc, rabbit, mapper).publishPending());
        verify(jdbc, never()).update(contains("SET published_at"), any(Object[].class));
    }

    private void stubPendingRow() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("id", UUID.class)).thenReturn(alertId);
        when(rs.getObject("device_id", UUID.class)).thenReturn(deviceId);
        when(rs.getObject("user_id", UUID.class)).thenReturn(userId);
        when(rs.getTimestamp("hour_start")).thenReturn(Timestamp.from(Instant.parse("2026-11-21T10:00:00Z")));
        when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(Instant.parse("2026-11-21T10:20:00Z")));
        when(rs.getBigDecimal("energy_kwh")).thenReturn(new BigDecimal("0.60"));
        when(rs.getBigDecimal("threshold_kwh")).thenReturn(new BigDecimal("0.50"));
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            RowMapper<?> rowMapper = invocation.getArgument(1);
            return List.of(rowMapper.mapRow(rs, 0));
        });
    }
}
