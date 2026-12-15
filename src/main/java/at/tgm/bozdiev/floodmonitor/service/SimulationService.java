package at.tgm.bozdiev.floodmonitor.service;

import at.tgm.bozdiev.floodmonitor.domain.*;
import at.tgm.bozdiev.floodmonitor.repository.FloodMonitorRepository;
import java.time.Clock;
import java.util.Random;

/** One shared generator writes measurements to the repository observed by every RPC client. */
public final class SimulationService {
    private final FloodMonitorRepository repository;
    private final WarningService warnings;
    private final Clock clock;
    private final Random random;
    public SimulationService(FloodMonitorRepository repository, WarningService warnings, Clock clock, Random random) {
        this.repository = repository; this.warnings = warnings; this.clock = clock; this.random = random;
    }
    public void tick() { for (Station station : repository.findStations()) generate(station); }
    public void generate(Station station) {
        if (!station.active()) return;
        Measurement previous = repository.findLatest(station.id()).orElse(null);
        if (previous != null && previous.status() == StationStatus.OFFLINE) return;
        double rain = Math.max(0, (previous == null ? 0 : previous.rainfall() * .7) + (random.nextDouble() < .15 ? random.nextDouble() * 30 : 0));
        double priorLevel = previous == null ? station.normalWaterLevel() : previous.waterLevel();
        double level = Math.max(0, priorLevel + .2 * (station.normalWaterLevel() + 3 * rain - priorLevel) + random.nextDouble(-1, 1));
        double flow = 120 * Math.pow(level / Math.max(1, station.normalWaterLevel()), 1.6);
        double temperature = Math.max(-10, Math.min(35, (previous == null ? 12 : previous.temperature()) + random.nextDouble(-1, 1)));
        double battery = Math.max(0, Math.min(100, (previous == null ? 90 : previous.batteryLevel()) - .3 + (temperature > 15 ? 1 : 0)));
        StationStatus status = battery <= 2 ? StationStatus.OFFLINE : battery < 15 ? StationStatus.MAINTENANCE : StationStatus.ONLINE;
        Measurement raw = new Measurement(station.id(), clock.instant(), level, flow, rain, temperature, battery, status, WarningLevel.NORMAL);
        repository.addMeasurement(new Measurement(station.id(), raw.timestamp(), level, flow, rain, temperature, battery, status, warnings.calculate(station, raw)));
    }
}
