package ro.utcn.ds.monitoringservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.monitoringservice.dto.response.OverconsumptionAlertResponse;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AlertQueryService {
    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public List<OverconsumptionAlertResponse> recent(Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        String sql = """
                SELECT a.id, a.device_id, a.hour_start, a.energy_kwh, a.threshold_kwh, a.created_at
                FROM overconsumption_alerts a
                JOIN monitored_devices d ON d.id = a.device_id
                """ + (admin ? "" : "WHERE a.user_id = ? AND d.user_id = ? AND d.active = TRUE\n")
                + "ORDER BY a.created_at DESC, a.id DESC LIMIT 50";
        var mapper = (org.springframework.jdbc.core.RowMapper<OverconsumptionAlertResponse>) (rs, row) ->
                new OverconsumptionAlertResponse(
                        rs.getObject("id", UUID.class), rs.getObject("device_id", UUID.class),
                        rs.getTimestamp("hour_start").toInstant(), rs.getBigDecimal("energy_kwh"),
                        rs.getBigDecimal("threshold_kwh"), rs.getTimestamp("created_at").toInstant());
        if (admin) return jdbc.query(sql, mapper);
        UUID userId = UUID.fromString(authentication.getName());
        return jdbc.query(sql, mapper, userId, userId);
    }
}
