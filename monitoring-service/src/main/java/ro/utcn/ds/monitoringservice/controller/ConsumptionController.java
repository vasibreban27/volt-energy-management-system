package ro.utcn.ds.monitoringservice.controller;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import ro.utcn.ds.monitoringservice.dto.response.DailyConsumptionResponse;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;
import ro.utcn.ds.monitoringservice.service.AlertQueryService;
import ro.utcn.ds.monitoringservice.dto.response.OverconsumptionAlertResponse;
import org.springframework.security.core.Authentication;
import java.util.List;
import java.time.LocalDate;
import java.util.UUID;
@RestController
@RequestMapping("/api/consumption")
@RequiredArgsConstructor
public class ConsumptionController {
    private final ConsumptionService consumptionService;
    private final AlertQueryService alertQueryService;

    @GetMapping("/alerts")
    public List<OverconsumptionAlertResponse> alerts(Authentication authentication) {
        return alertQueryService.recent(authentication);
    }
    @GetMapping("/daily")
    public DailyConsumptionResponse daily(@RequestParam UUID deviceId,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
        return consumptionService.daily(deviceId, date);
    }
}
