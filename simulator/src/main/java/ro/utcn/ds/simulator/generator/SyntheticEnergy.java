package ro.utcn.ds.simulator.generator;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

@Component
public class SyntheticEnergy {
    private final Duration interval;
    private final ZoneId zone;

    public SyntheticEnergy(@Value("${simulator.interval:10m}") Duration interval,
            @Value("${simulator.zone:Europe/Bucharest}") String zoneName) {
        if (interval.isZero() || interval.isNegative()) {
            throw new IllegalArgumentException("Simulator interval must be positive");
        }
        this.interval = interval;
        this.zone = ZoneId.of(zoneName);
    }

    public BigDecimal forInterval(Instant timestamp, double baseKw, double fluctuation) {
        int hour = timestamp.atZone(zone).getHour();
        double dailyFactor = hour < 6 ? 0.45
                : hour < 9 ? 0.9
                : hour < 17 ? 1.0
                : hour < 23 ? 1.6 : 0.8;
        double hours = interval.toNanos() / 3_600_000_000_000.0;
        return BigDecimal.valueOf(baseKw * dailyFactor * fluctuation * hours)
                .setScale(6, RoundingMode.HALF_UP);
    }
}
