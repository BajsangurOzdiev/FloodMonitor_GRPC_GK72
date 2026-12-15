package at.tgm.bozdiev.floodmonitor.repository;

import at.tgm.bozdiev.floodmonitor.domain.Measurement;
import at.tgm.bozdiev.floodmonitor.domain.Station;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Concurrent in-memory storage; listeners receive only newly committed measurements. */
public final class FloodMonitorRepository {
    private final Map<String, Station> stations = new ConcurrentHashMap<>();
    private final Map<String, CopyOnWriteArrayList<Measurement>> measurements = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Consumer<Measurement>> listeners = new CopyOnWriteArrayList<>();

    public FloodMonitorRepository(Collection<Station> initialStations) {
        initialStations.forEach(s -> { stations.put(s.id(), s); measurements.put(s.id(), new CopyOnWriteArrayList<>()); });
    }
    public List<Station> findStations() { return stations.values().stream().sorted(Comparator.comparing(Station::id)).toList(); }
    public Optional<Station> findStation(String id) { return Optional.ofNullable(stations.get(id)); }
    public void saveStation(Station station) { stations.put(station.id(), station); measurements.computeIfAbsent(station.id(), k -> new CopyOnWriteArrayList<>()); }
    public List<Measurement> findMeasurements(String id) { return List.copyOf(measurements.getOrDefault(id, new CopyOnWriteArrayList<>())); }
    public Optional<Measurement> findLatest(String id) {
        List<Measurement> values = measurements.get(id);
        return values == null || values.isEmpty() ? Optional.empty() : Optional.of(values.get(values.size() - 1));
    }
    public void addMeasurement(Measurement measurement) {
        measurements.computeIfAbsent(measurement.stationId(), k -> new CopyOnWriteArrayList<>()).add(measurement);
        for (Consumer<Measurement> listener : listeners) listener.accept(measurement);
    }
    public AutoCloseable subscribe(Consumer<Measurement> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }
    public int subscriberCount() { return listeners.size(); }
}
