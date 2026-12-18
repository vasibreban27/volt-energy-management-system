package ro.utcn.ds.monitoringservice;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import ro.utcn.ds.monitoringservice.service.AlertQueryService;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AlertQueryServiceTest {
    @Test
    void clientHistoryRequiresBothOriginalAndCurrentOwnership() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        var authentication = new UsernamePasswordAuthenticationToken(userId.toString(), "",
                List.of(new SimpleGrantedAuthority("ROLE_CLIENT")));
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        assertTrue(new AlertQueryService(jdbc).recent(authentication).isEmpty());

        verify(jdbc).query(contains("a.user_id = ? AND d.user_id = ? AND d.active = TRUE"),
                any(RowMapper.class), eq(userId), eq(userId));
    }
}
