package at.tgm.bozdiev.floodmonitor;

import at.tgm.bozdiev.floodmonitor.domain.*;
import at.tgm.bozdiev.floodmonitor.grpc.FloodMonitorGrpcService;
import at.tgm.bozdiev.floodmonitor.mapper.ProtoMapper;
import at.tgm.bozdiev.floodmonitor.repository.FloodMonitorRepository;
import at.tgm.bozdiev.floodmonitor.service.*;
import at.tgm.bozdiev.floodmonitor.proto.FloodMonitorServiceGrpc;
import at.tgm.bozdiev.floodmonitor.proto.ListStationsRequest;
import at.tgm.bozdiev.floodmonitor.proto.GetStationRequest;
import at.tgm.bozdiev.floodmonitor.proto.GetLatestMeasurementRequest;
import at.tgm.bozdiev.floodmonitor.proto.ListMeasurementsRequest;
import at.tgm.bozdiev.floodmonitor.proto.SubscribeMeasurementsRequest;
import io.grpc.*;
import io.grpc.inprocess.*;
import io.grpc.stub.*;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class FloodMonitorGrpcIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private FloodMonitorRepository repository;
    private FloodMonitorService service;
    private ManagedChannel channel;
    private Server server;
    private FloodMonitorServiceGrpc.FloodMonitorServiceBlockingStub client;
    private final Station a = new Station("ST-001", "Pegel Linz", "Donau", new Location(48.3,14.2), 300,450,550,true);
    private final Station b = new Station("ST-002", "Wehr Steyr", "Steyr", new Location(48.0,14.4), 150,250,350,true);
    private final Station c = new Station("ST-003", "Pegel Krems", "Donau", new Location(48.4,15.6), 250,400,500,false);

    @BeforeEach void setUp() throws Exception {
        repository = new FloodMonitorRepository(List.of(a,b,c));
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new FloodMonitorService(repository, new WarningService(clock), clock);
        seed(a, NOW.minusSeconds(120), 449, WarningLevel.NORMAL);
        seed(a, NOW.minusSeconds(60), 450, WarningLevel.WARNING);
        seed(a, NOW, 550, WarningLevel.CRITICAL);
        seed(b, NOW, 250, WarningLevel.WARNING);
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor().addService(new FloodMonitorGrpcService(service, 8)).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        client = FloodMonitorServiceGrpc.newBlockingStub(channel);
    }
    @AfterEach void tearDown() throws Exception { channel.shutdownNow().awaitTermination(2, TimeUnit.SECONDS); server.shutdownNow().awaitTermination(2, TimeUnit.SECONDS); }
    private void seed(Station station, Instant time, double level, WarningLevel warning) {
        repository.addMeasurement(new Measurement(station.id(),time,level,1.5,0,12,90,StationStatus.ONLINE,warning));
    }

    @Test void retrievesAllStations() { assertEquals(3, client.listStations(ListStationsRequest.getDefaultInstance()).getStationsCount()); }
    @Test void retrievesExistingStation() { assertEquals("Pegel Linz", client.getStation(GetStationRequest.newBuilder().setStationId("ST-001").build()).getName()); }
    @Test void unknownStationReturnsNotFound() {
        StatusRuntimeException e = assertThrows(StatusRuntimeException.class, () -> client.getStation(GetStationRequest.newBuilder().setStationId("NOPE").build()));
        assertEquals(Status.Code.NOT_FOUND,e.getStatus().getCode());
    }
    @Test void missingStationIdIsInvalidArgument() {
        StatusRuntimeException e=assertThrows(StatusRuntimeException.class,()->client.getStation(GetStationRequest.getDefaultInstance())); assertEquals(Status.Code.INVALID_ARGUMENT,e.getStatus().getCode());
    }
    @Test void retrievesLatestMeasurement() { assertEquals(550, client.getLatestMeasurement(GetLatestMeasurementRequest.newBuilder().setStationId("ST-001").build()).getWaterLevel()); }
    @Test void filtersMeasurementsByTimePeriod() {
        var r = client.listMeasurements(ListMeasurementsRequest.newBuilder().setStationId("ST-001").setFrom(ProtoMapper.timestamp(NOW.minusSeconds(90))).setTo(ProtoMapper.timestamp(NOW.minusSeconds(30))).build());
        assertEquals(1,r.getMeasurementsCount()); assertEquals(450,r.getMeasurements(0).getWaterLevel());
    }
    @Test void rejectsPeriodFromAfterTo() {
        StatusRuntimeException e = assertThrows(StatusRuntimeException.class, () -> client.listMeasurements(ListMeasurementsRequest.newBuilder().setStationId("ST-001").setFrom(ProtoMapper.timestamp(NOW)).setTo(ProtoMapper.timestamp(NOW.minusSeconds(10))).build()));
        assertEquals(Status.Code.INVALID_ARGUMENT,e.getStatus().getCode());
    }
    @Test void omittedIsActiveDiffersFromFalse() {
        assertEquals(3,client.listStations(ListStationsRequest.getDefaultInstance()).getStationsCount());
        assertEquals(List.of("ST-003"),client.listStations(ListStationsRequest.newBuilder().setIsActive(false).build()).getStationsList().stream().map(s -> s.getId()).toList());
    }
    @Test void warningThresholdIsInclusive() { assertEquals(WarningLevel.WARNING,service.currentLevel(b)); }
    @Test void criticalThresholdIsInclusive() { assertEquals(WarningLevel.CRITICAL,service.currentLevel(a)); }
    @Test void belowWarningThresholdIsNormal() { assertEquals(WarningLevel.NORMAL,new WarningService(Clock.fixed(NOW,ZoneOffset.UTC)).calculate(a,repository.findMeasurements(a.id()).get(0))); }
    @Test void defaultLimitAndOutOfRangeLimit() {
        var defaultResult=client.listMeasurements(ListMeasurementsRequest.newBuilder().setStationId("ST-001").build()); assertEquals(3,defaultResult.getMeasurementsCount());
        assertEquals(3,client.listMeasurements(ListMeasurementsRequest.newBuilder().setStationId("ST-001").setLimit(1000).build()).getMeasurementsCount());
        StatusRuntimeException e=assertThrows(StatusRuntimeException.class,()->client.listMeasurements(ListMeasurementsRequest.newBuilder().setStationId("ST-001").setLimit(1001).build())); assertEquals(Status.Code.INVALID_ARGUMENT,e.getStatus().getCode());
        StatusRuntimeException zero=assertThrows(StatusRuntimeException.class,()->client.listMeasurements(ListMeasurementsRequest.newBuilder().setStationId("ST-001").setLimit(0).build())); assertEquals(Status.Code.INVALID_ARGUMENT,zero.getStatus().getCode());
    }
    @Test void returnsEmptyListWhenNothingMatches() {
        var r=client.listMeasurements(ListMeasurementsRequest.newBuilder().setStationId("ST-001").setFrom(ProtoMapper.timestamp(NOW.plusSeconds(60))).build()); assertTrue(r.getMeasurementsList().isEmpty());
    }
    @Test void streamsMultipleNewMeasurementsOnly() throws Exception {
        CountDownLatch latch=new CountDownLatch(2); List<at.tgm.bozdiev.floodmonitor.proto.Measurement> received=new CopyOnWriteArrayList<>();
        var async=FloodMonitorServiceGrpc.newStub(channel);
        async.subscribeMeasurements(SubscribeMeasurementsRequest.newBuilder().setStationId("ST-001").build(),new StreamObserver<>() {
            public void onNext(at.tgm.bozdiev.floodmonitor.proto.Measurement m){received.add(m);latch.countDown();} public void onError(Throwable t){} public void onCompleted(){}
        });
        Thread.sleep(30); seed(a,NOW.plusSeconds(1),451,WarningLevel.WARNING); seed(a,NOW.plusSeconds(2),452,WarningLevel.WARNING);
        assertTrue(latch.await(2,TimeUnit.SECONDS)); assertEquals(2,received.size());
    }
    @Test void streamFiltersOtherStationsAndWarningLevels() throws Exception {
        CountDownLatch latch=new CountDownLatch(1); List<at.tgm.bozdiev.floodmonitor.proto.Measurement> received=new CopyOnWriteArrayList<>();
        FloodMonitorServiceGrpc.newStub(channel).subscribeMeasurements(SubscribeMeasurementsRequest.newBuilder().setStationId("ST-001").setWarningLevel(ProtoMapper.warning(WarningLevel.CRITICAL)).build(),new StreamObserver<>() {
            public void onNext(at.tgm.bozdiev.floodmonitor.proto.Measurement m){received.add(m);latch.countDown();} public void onError(Throwable t){} public void onCompleted(){}
        });
        Thread.sleep(30); seed(b,NOW.plusSeconds(1),400,WarningLevel.CRITICAL); seed(a,NOW.plusSeconds(2),449,WarningLevel.NORMAL); seed(a,NOW.plusSeconds(3),551,WarningLevel.CRITICAL);
        assertTrue(latch.await(2,TimeUnit.SECONDS)); assertEquals(1,received.size()); assertEquals("ST-001",received.get(0).getStationId());
    }
    @Test void removesSubscriptionAfterClientCancellation() throws Exception {
        CountDownLatch started=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<ClientCallStreamObserver<SubscribeMeasurementsRequest>> callRef=new java.util.concurrent.atomic.AtomicReference<>();
        FloodMonitorServiceGrpc.newStub(channel).subscribeMeasurements(SubscribeMeasurementsRequest.newBuilder().setStationId("ST-001").build(),new ClientResponseObserver<SubscribeMeasurementsRequest,at.tgm.bozdiev.floodmonitor.proto.Measurement>() {
            public void beforeStart(ClientCallStreamObserver<SubscribeMeasurementsRequest> requestStream) { callRef.set(requestStream); started.countDown(); }
            public void onNext(at.tgm.bozdiev.floodmonitor.proto.Measurement m){} public void onError(Throwable t){} public void onCompleted(){}
        });
        assertTrue(started.await(1,TimeUnit.SECONDS));
        long registeredByServer=System.nanoTime()+TimeUnit.SECONDS.toNanos(2); while(repository.subscriberCount()!=1 && System.nanoTime()<registeredByServer) Thread.sleep(5);
        assertEquals(1,repository.subscriberCount()); callRef.get().cancel("test cleanup",null);
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(2); while(repository.subscriberCount()!=0 && System.nanoTime()<end) Thread.sleep(5);
        assertEquals(0,repository.subscriberCount());
    }
    @Test void mapperPreservesTimestampAndEnums() {
        var original=new at.tgm.bozdiev.floodmonitor.domain.Measurement("ST-001",NOW,321,42,3,14,78,StationStatus.MAINTENANCE,WarningLevel.WARNING);
        var mapped=ProtoMapper.measurement(original,original.warningLevel());
        assertEquals(NOW,ProtoMapper.instant(mapped.getTimestamp())); assertEquals(at.tgm.bozdiev.floodmonitor.proto.WarningLevel.WARNING_LEVEL_WARNING,mapped.getWarningLevel()); assertEquals(at.tgm.bozdiev.floodmonitor.proto.StationStatus.STATION_STATUS_MAINTENANCE,mapped.getStatus());
    }

    @Test void delayedRequestObservesDeadlineExceeded() throws Exception {
        channel.shutdownNow().awaitTermination(1,TimeUnit.SECONDS); server.shutdownNow().awaitTermination(1,TimeUnit.SECONDS);
        String name=InProcessServerBuilder.generateName();
        ServerInterceptor delay=new ServerInterceptor() {
            public <ReqT,RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT,RespT> call, Metadata headers, ServerCallHandler<ReqT,RespT> next) {
                if (call.getMethodDescriptor().getFullMethodName().endsWith("/GetStation")) {
                    try { Thread.sleep(250); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                return next.startCall(call,headers);
            }
        };
        server=InProcessServerBuilder.forName(name).executor(Executors.newCachedThreadPool(r->{Thread t=new Thread(r);t.setDaemon(true);return t;})).addService(ServerInterceptors.intercept(new FloodMonitorGrpcService(service,8),delay)).build().start();
        channel=InProcessChannelBuilder.forName(name).build();
        StatusRuntimeException e=assertThrows(StatusRuntimeException.class,()->FloodMonitorServiceGrpc.newBlockingStub(channel).withDeadlineAfter(25,TimeUnit.MILLISECONDS).getStation(GetStationRequest.newBuilder().setStationId("ST-001").build()));
        assertEquals(Status.Code.DEADLINE_EXCEEDED,e.getStatus().getCode());
    }
}
