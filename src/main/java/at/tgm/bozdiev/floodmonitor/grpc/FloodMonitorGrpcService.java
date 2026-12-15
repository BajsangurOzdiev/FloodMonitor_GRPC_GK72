package at.tgm.bozdiev.floodmonitor.grpc;

import at.tgm.bozdiev.floodmonitor.domain.*;
import at.tgm.bozdiev.floodmonitor.mapper.ProtoMapper;
import at.tgm.bozdiev.floodmonitor.service.FloodMonitorService;
import at.tgm.bozdiev.floodmonitor.proto.*;
import io.grpc.*;
import io.grpc.stub.StreamObserver;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

public final class FloodMonitorGrpcService extends FloodMonitorServiceGrpc.FloodMonitorServiceImplBase {
    private final FloodMonitorService service;
    private final int streamBufferSize;
    public FloodMonitorGrpcService(FloodMonitorService service, int streamBufferSize) { this.service = service; this.streamBufferSize = streamBufferSize; }
    private static StatusRuntimeException invalid(String message) { return Status.INVALID_ARGUMENT.withDescription(message).asRuntimeException(); }
    private static StatusRuntimeException notFound(String message) { return Status.NOT_FOUND.withDescription(message).asRuntimeException(); }
    private static StatusRuntimeException internal() { return Status.INTERNAL.withDescription("Unerwarteter interner Fehler").asRuntimeException(); }
    private static void id(String value) { if (value == null || value.isBlank()) throw invalid("stationId ist erforderlich"); }
    private static at.tgm.bozdiev.floodmonitor.domain.WarningLevel optionalLevel(boolean present, at.tgm.bozdiev.floodmonitor.proto.WarningLevel value) {
        if (!present) return null;
        try { return ProtoMapper.warning(value); } catch (IllegalArgumentException ex) { throw invalid(ex.getMessage()); }
    }
    private static StatusRuntimeException map(Throwable error) {
        if (error instanceof StatusRuntimeException status) return status;
        if (error instanceof FloodMonitorService.NotFound) return notFound(error.getMessage());
        if (error instanceof FloodMonitorService.InvalidInput || error instanceof IllegalArgumentException) return invalid(error.getMessage());
        return internal();
    }
    private static void fail(StreamObserver<?> observer, Throwable error) { observer.onError(map(error)); }
    private <T> void unary(StreamObserver<T> observer, java.util.concurrent.Callable<T> action) {
        try { observer.onNext(action.call()); observer.onCompleted(); }
        catch (Throwable ex) { fail(observer, ex); }
    }
    @Override public void listStations(ListStationsRequest r, StreamObserver<ListStationsResponse> o) {
        unary(o, () -> ListStationsResponse.newBuilder().addAllStations(service.listStations(r.getRiver(), r.hasIsActive() ? r.getIsActive() : null,
                optionalLevel(r.hasWarningLevel(), r.getWarningLevel())).stream().map(ProtoMapper::station).toList()).build());
    }
    @Override public void getStation(GetStationRequest r, StreamObserver<at.tgm.bozdiev.floodmonitor.proto.Station> o) {
        unary(o, () -> { id(r.getStationId()); return ProtoMapper.station(service.getStation(r.getStationId())); });
    }
    @Override public void getLatestMeasurement(GetLatestMeasurementRequest r, StreamObserver<at.tgm.bozdiev.floodmonitor.proto.Measurement> o) {
        unary(o, () -> { id(r.getStationId()); at.tgm.bozdiev.floodmonitor.domain.Measurement m = service.latest(r.getStationId());
            return ProtoMapper.measurement(m, service.currentLevel(service.getStation(r.getStationId()))); });
    }
    @Override public void listMeasurements(ListMeasurementsRequest r, StreamObserver<ListMeasurementsResponse> o) {
        unary(o, () -> {
            id(r.getStationId());
            InstantRange range = new InstantRange(r.hasFrom() ? ProtoMapper.instant(r.getFrom()) : null, r.hasTo() ? ProtoMapper.instant(r.getTo()) : null);
            var result = service.listMeasurements(r.getStationId(), range.from, range.to, r.hasLimit() ? r.getLimit() : null, optionalLevel(r.hasWarningLevel(), r.getWarningLevel()));
            var b = ListMeasurementsResponse.newBuilder();
            for (at.tgm.bozdiev.floodmonitor.domain.Measurement m : result) b.addMeasurements(ProtoMapper.measurement(m, m.warningLevel()));
            return b.build();
        });
    }
    @Override public void listAlerts(ListAlertsRequest r, StreamObserver<ListAlertsResponse> o) {
        unary(o, () -> ListAlertsResponse.newBuilder().addAllAlerts(service.listAlerts(r.getRiver(), optionalLevel(r.hasWarningLevel(), r.getWarningLevel()))
                .stream().map(ProtoMapper::alert).toList()).build());
    }
    @Override public void subscribeMeasurements(SubscribeMeasurementsRequest r, StreamObserver<at.tgm.bozdiev.floodmonitor.proto.Measurement> observer) {
        final Subscriber subscriber;
        try {
            id(r.getStationId()); service.getStation(r.getStationId());
            at.tgm.bozdiev.floodmonitor.domain.WarningLevel level = optionalLevel(r.hasWarningLevel(), r.getWarningLevel());
            Predicate<at.tgm.bozdiev.floodmonitor.domain.Measurement> matches = m -> m.stationId().equals(r.getStationId()) && (level == null || m.warningLevel() == level);
            subscriber = new Subscriber(observer, matches);
            subscriber.registration = service.repository().subscribe(subscriber::offer);
            subscriber.start();
        } catch (Throwable ex) { fail(observer, ex); return; }
        Context.current().addListener(ctx -> subscriber.cancel(), Runnable::run);
    }
    private record InstantRange(java.time.Instant from, java.time.Instant to) { }

    private final class Subscriber {
        private final StreamObserver<at.tgm.bozdiev.floodmonitor.proto.Measurement> observer;
        private final Predicate<at.tgm.bozdiev.floodmonitor.domain.Measurement> matches;
        private final ArrayBlockingQueue<at.tgm.bozdiev.floodmonitor.domain.Measurement> queue = new ArrayBlockingQueue<>(streamBufferSize);
        private final AtomicBoolean terminal = new AtomicBoolean();
        private AutoCloseable registration;
        private volatile Thread worker;
        private Subscriber(StreamObserver<at.tgm.bozdiev.floodmonitor.proto.Measurement> observer, Predicate<at.tgm.bozdiev.floodmonitor.domain.Measurement> matches) { this.observer = observer; this.matches = matches; }
        private void start() { worker = new Thread(this::deliver, "flood-stream"); worker.setDaemon(true); worker.start(); }
        private void offer(at.tgm.bozdiev.floodmonitor.domain.Measurement m) {
            if (terminal.get() || !matches.test(m)) return;
            if (!queue.offer(m)) terminate(Status.RESOURCE_EXHAUSTED.withDescription("Client ist zu langsam; Subscription-Puffer voll").asRuntimeException());
        }
        private void deliver() {
            try {
                while (!terminal.get()) {
                    at.tgm.bozdiev.floodmonitor.domain.Measurement m = queue.take();
                    synchronized (observer) { if (!terminal.get()) observer.onNext(ProtoMapper.measurement(m, m.warningLevel())); }
                }
            } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            catch (Throwable ex) { terminate(map(ex)); }
        }
        private void cancel() { terminate(null); }
        private void terminate(Throwable error) {
            if (!terminal.compareAndSet(false, true)) return;
            try { if (registration != null) registration.close(); } catch (Exception ignored) { }
            if (error != null) {
                try { synchronized (observer) { observer.onError(error); } }
                catch (RuntimeException ignored) { /* The peer may have cancelled concurrently. */ }
            }
            Thread t = worker;
            if (t != null && t != Thread.currentThread()) t.interrupt();
        }
    }
}
