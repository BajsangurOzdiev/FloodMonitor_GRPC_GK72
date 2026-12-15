package at.tgm.bozdiev.floodmonitor.service;

import at.tgm.bozdiev.floodmonitor.domain.*;
import java.time.*;

public final class WarningService {
    public static final Duration MAX_AGE = Duration.ofMinutes(30);
    private final Clock clock;
    public WarningService(Clock clock) { this.clock = clock; }
    public WarningLevel calculate(Station station, Measurement measurement) {
        if (station == null || measurement == null || measurement.timestamp().isBefore(clock.instant().minus(MAX_AGE))) return WarningLevel.UNKNOWN;
        if (measurement.waterLevel() >= station.criticalWaterLevel()) return WarningLevel.CRITICAL;
        if (measurement.waterLevel() >= station.warningWaterLevel()) return WarningLevel.WARNING;
        return WarningLevel.NORMAL;
    }
}
