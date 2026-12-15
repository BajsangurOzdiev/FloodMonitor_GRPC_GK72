package at.tgm.bozdiev.floodmonitor.service;

import at.tgm.bozdiev.floodmonitor.domain.*;
import at.tgm.bozdiev.floodmonitor.repository.FloodMonitorRepository;
import java.time.*;
import java.util.*;

public final class FloodMonitorService {
    public static final int DEFAULT_LIMIT = 100;
    public static final int MAX_LIMIT = 1000;
    private final FloodMonitorRepository repository;
    private final WarningService warnings;
    private final Clock clock;
    public FloodMonitorService(FloodMonitorRepository repository, WarningService warnings, Clock clock) {
        this.repository = repository; this.warnings = warnings; this.clock = clock;
    }
    public List<Station> listStations(String river, Boolean active, WarningLevel level) {
        return repository.findStations().stream()
                .filter(s -> river == null || river.isBlank() || s.river().equalsIgnoreCase(river))
                .filter(s -> active == null || s.active() == active)
                .filter(s -> level == null || currentLevel(s) == level).toList();
    }
    public Station getStation(String id) { return repository.findStation(id).orElseThrow(() -> new NotFound("Station " + id + " wurde nicht gefunden")); }
    public Measurement latest(String id) { getStation(id); return repository.findLatest(id).orElseThrow(() -> new NotFound("Für Station " + id + " liegt noch keine Messung vor")); }
    public List<Measurement> listMeasurements(String id, Instant from, Instant to, Integer limit, WarningLevel level) {
        getStation(id);
        if (from != null && to != null && from.isAfter(to)) throw new InvalidInput("from darf nicht nach to liegen");
        int max = limit == null ? DEFAULT_LIMIT : limit;
        if (max < 1 || max > MAX_LIMIT) throw new InvalidInput("limit muss zwischen 1 und " + MAX_LIMIT + " liegen");
        List<Measurement> result = repository.findMeasurements(id).stream()
                .filter(m -> from == null || !m.timestamp().isBefore(from))
                .filter(m -> to == null || !m.timestamp().isAfter(to))
                .filter(m -> level == null || m.warningLevel() == level).toList();
        return result.size() <= max ? result : result.subList(result.size() - max, result.size());
    }
    public List<Alert> listAlerts(String river, WarningLevel requested) {
        List<Alert> alerts = new ArrayList<>();
        for (Station station : repository.findStations()) {
            if (river != null && !river.isBlank() && !station.river().equalsIgnoreCase(river)) continue;
            Measurement latest = repository.findLatest(station.id()).orElse(null);
            WarningLevel level = warnings.calculate(station, latest);
            boolean isCurrentAlert = level == WarningLevel.WARNING || level == WarningLevel.CRITICAL;
            boolean include = isCurrentAlert && (requested == null || level == requested);
            if (include && latest != null) alerts.add(new Alert(station, latest, level));
        }
        return List.copyOf(alerts);
    }
    public WarningLevel currentLevel(Station station) { return warnings.calculate(station, repository.findLatest(station.id()).orElse(null)); }
    public FloodMonitorRepository repository() { return repository; }
    public Clock clock() { return clock; }

    public record Alert(Station station, Measurement measurement, WarningLevel level) { }
    public static final class NotFound extends RuntimeException { public NotFound(String m) { super(m); } }
    public static final class InvalidInput extends RuntimeException { public InvalidInput(String m) { super(m); } }
}
