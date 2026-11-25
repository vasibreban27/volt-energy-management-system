package ro.utcn.ds.monitoringservice.dto.response;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
public record DailyConsumptionResponse(UUID deviceId, LocalDate date,
                                        List<HourlyConsumptionResponse> hourlyConsumption) {}
