package ro.utcn.ds.userservice.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserSyncOutboxPublisherTest {

    @Test
    void failureStopsTheBatchButKeepsEarlierConfirmedEventsMarked() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            RowMapper<?> mapper = invocation.getArgument(1);
            List<Object> rows = new ArrayList<>();
            for (long id = 1; id <= 3; id++) {
                ResultSet rs = mock(ResultSet.class);
                when(rs.getLong(1)).thenReturn(id);
                when(rs.getString(2)).thenReturn("{\"eventId\":" + id + "}");
                rows.add(mapper.mapRow(rs, (int) id));
            }
            return rows;
        });
        doAnswer(invocation -> {
            CorrelationData confirmation = invocation.getArgument(3);
            boolean ack = !"2".equals(confirmation.getId());
            confirmation.getFuture().complete(new CorrelationData.Confirm(ack, ack ? null : "nack"));
            return null;
        }).when(rabbit).convertAndSend(eq("sync.events"), eq("user.changed"), anyString(), any(CorrelationData.class));

        assertDoesNotThrow(() -> new UserSyncOutboxPublisher(jdbc, rabbit).publishPending());

        verify(jdbc).update(contains("SET published_at"), eq(1L));
        verify(jdbc, never()).update(contains("SET published_at"), eq(2L));
        // Event 3 waits for the next run so events keep their order.
        verify(rabbit, times(2)).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));
    }
}
