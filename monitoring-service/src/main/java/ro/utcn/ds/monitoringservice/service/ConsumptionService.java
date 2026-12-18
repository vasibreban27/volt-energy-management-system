package ro.utcn.ds.monitoringservice.service;
import ro.utcn.ds.monitoringservice.dto.request.EnergyMeasurementMessage;
import ro.utcn.ds.monitoringservice.dto.request.DeviceSyncEvent;
import ro.utcn.ds.monitoringservice.dto.response.DailyConsumptionResponse;
import java.time.LocalDate;
import java.util.UUID;
public interface ConsumptionService {
    void ingest(EnergyMeasurementMessage message);
    void synchronizeDevice(DeviceSyncEvent message);
    DailyConsumptionResponse daily(UUID deviceId, LocalDate day);
}
