package ro.utcn.ds.simulator.generator;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.UUID;

@Component
public class SyntheticEnergy {
    public enum Profile { REFRIGERATOR, WASHING_MACHINE, GENERAL }

    private final long intervalMillis;
    private final ZoneId zone;

    public SyntheticEnergy(@Value("${simulator.interval:10m}") Duration interval,
                           @Value("${simulator.zone:Europe/Bucharest}") String zoneName) {
        if (interval.compareTo(Duration.ofSeconds(1)) < 0
                || Duration.ofHours(1).toMillis() % interval.toMillis() != 0) {
            throw new IllegalArgumentException("Simulator interval must be at least one second and divide one hour");
        }
        this.intervalMillis = interval.toMillis();
        this.zone = ZoneId.of(zoneName);
    }

    public Duration slotLength() {
        return Duration.ofMillis(intervalMillis);
    }

    public Instant slotStart(Instant now) {
        return Instant.ofEpochMilli(Math.floorDiv(now.toEpochMilli(), intervalMillis) * intervalMillis);
    }

    public Profile profileFor(String name) {
        String normalized = name == null ? "" : Normalizer.normalize(name.toLowerCase(Locale.ROOT),
                Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        if (normalized.contains("frigider") || normalized.contains("refrigerator")
                || normalized.contains("fridge")) return Profile.REFRIGERATOR;
        if (normalized.contains("spalat") || normalized.contains("washing machine")
                || normalized.contains("washer")) return Profile.WASHING_MACHINE;
        return Profile.GENERAL;
    }

    public BigDecimal forInterval(UUID deviceId, String name, Instant slotStart) {
        Profile profile = profileFor(name);
        long seed = Long.rotateLeft(deviceId.getMostSignificantBits(), 17)
                ^ deviceId.getLeastSignificantBits() ^ 0x6a09e667f3bcc909L;
        long slot = Math.floorDiv(slotStart.toEpochMilli(), intervalMillis);
        double individualFactor = 0.85 + new SplittableRandom(seed).nextDouble() * 0.30;
        double variation = 0.96 + new SplittableRandom(seed ^ Long.rotateLeft(slot, 23)).nextDouble() * 0.08;
        var local = slotStart.atZone(zone);
        int minuteOfDay = local.getHour() * 60 + local.getMinute();
        double powerKw = switch (profile) {
            case REFRIGERATOR -> Math.floorMod(minuteOfDay + Math.floorMod(seed, 40), 40) < 20
                    ? 0.18 : 0.035;
            case WASHING_MACHINE -> {
                int cycleMinute = minuteOfDay - 18 * 60;
                if (cycleMinute < 0 || cycleMinute >= 120) yield 0.008;
                if (cycleMinute < 20 || cycleMinute >= 100) yield 0.35;
                if (cycleMinute < 70) yield 1.4;
                yield 0.65;
            }
            case GENERAL -> {
                double base = 0.3 + new SplittableRandom(seed ^ 0x3c6ef372fe94f82bL).nextDouble() * 0.7;
                double dayFactor = local.getHour() < 6 ? 0.5 : local.getHour() < 17 ? 1.0
                        : local.getHour() < 23 ? 1.35 : 0.8;
                yield base * dayFactor;
            }
        };
        double hours = intervalMillis / 3_600_000.0;
        return BigDecimal.valueOf(powerKw * individualFactor * variation * hours)
                .setScale(6, RoundingMode.HALF_UP);
    }
}
