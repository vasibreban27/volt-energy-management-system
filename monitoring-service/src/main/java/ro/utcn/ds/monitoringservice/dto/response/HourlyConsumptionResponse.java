package ro.utcn.ds.monitoringservice.dto.response;
import java.math.BigDecimal;
public record HourlyConsumptionResponse(int hour, BigDecimal energyKwh) {}
