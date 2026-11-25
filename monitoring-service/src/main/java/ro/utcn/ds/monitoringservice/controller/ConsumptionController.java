package ro.utcn.ds.monitoringservice.controller;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import ro.utcn.ds.monitoringservice.dto.response.DailyConsumptionResponse;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;
import java.time.LocalDate;
import java.util.UUID;
@RestController
@RequestMapping("/api/consumption")
@RequiredArgsConstructor
public class ConsumptionController {
    private final ConsumptionService consumptionService;
    @GetMapping("/daily")
    public DailyConsumptionResponse daily(@RequestParam UUID deviceId,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
        return consumptionService.daily(deviceId, date);
    }
}
