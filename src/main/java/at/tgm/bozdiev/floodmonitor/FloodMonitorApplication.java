package at.tgm.bozdiev.floodmonitor;

import at.tgm.bozdiev.floodmonitor.domain.*;
import at.tgm.bozdiev.floodmonitor.grpc.FloodMonitorGrpcService;
import at.tgm.bozdiev.floodmonitor.repository.FloodMonitorRepository;
import at.tgm.bozdiev.floodmonitor.service.*;
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import java.time.Clock;
import java.util.List;
import java.util.Random;
import java.util.concurrent.*;

public final class FloodMonitorApplication {
    private FloodMonitorApplication() { }
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("FLOODMONITOR_PORT", "9090"));
        long interval = Long.parseLong(System.getenv().getOrDefault("SIMULATION_INTERVAL_MS", "5000"));
        if (interval < 100) throw new IllegalArgumentException("SIMULATION_INTERVAL_MS muss mindestens 100 sein");
        Clock clock = Clock.systemUTC();
        FloodMonitorRepository repository = new FloodMonitorRepository(List.of(
                new Station("ST-001", "Pegel Linz", "Donau", new Location(48.3069, 14.2858), 300, 450, 550, true),
                new Station("ST-002", "Wehr Steyr", "Steyr", new Location(48.0427, 14.4213), 150, 250, 350, true),
                new Station("ST-003", "Pegel Krems", "Donau", new Location(48.4100, 15.6000), 250, 400, 500, true)));
        WarningService warnings = new WarningService(clock);
        FloodMonitorService service = new FloodMonitorService(repository, warnings, clock);
        SimulationService simulation = new SimulationService(repository, warnings, clock, new Random());
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "flood-simulator"); t.setDaemon(true); return t; });
        scheduler.scheduleAtFixedRate(simulation::tick, 0, interval, TimeUnit.MILLISECONDS);
        Server server = NettyServerBuilder.forPort(port).addService(new FloodMonitorGrpcService(service, 64)).build().start();
        System.out.println("Bozdiev FloodMonitor gRPC server listening on port " + port + " (simulation " + interval + " ms)");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { scheduler.shutdownNow(); server.shutdown(); }));
        server.awaitTermination();
    }
}
