package at.tgm.bozdiev.floodmonitor.mapper;

import at.tgm.bozdiev.floodmonitor.domain.*;
import at.tgm.bozdiev.floodmonitor.service.FloodMonitorService.Alert;
import com.google.protobuf.Timestamp;
import java.time.Instant;

public final class ProtoMapper {
    private ProtoMapper() { }
    public static Timestamp timestamp(Instant value) { return Timestamp.newBuilder().setSeconds(value.getEpochSecond()).setNanos(value.getNano()).build(); }
    public static Instant instant(Timestamp value) {
        if (!com.google.protobuf.util.Timestamps.isValid(value)) throw new IllegalArgumentException("Timestamp ist ungültig");
        return Instant.ofEpochSecond(value.getSeconds(), value.getNanos());
    }
    public static at.tgm.bozdiev.floodmonitor.proto.WarningLevel warning(WarningLevel v) {
        return switch (v) {
            case NORMAL -> at.tgm.bozdiev.floodmonitor.proto.WarningLevel.WARNING_LEVEL_NORMAL;
            case WARNING -> at.tgm.bozdiev.floodmonitor.proto.WarningLevel.WARNING_LEVEL_WARNING;
            case CRITICAL -> at.tgm.bozdiev.floodmonitor.proto.WarningLevel.WARNING_LEVEL_CRITICAL;
            case UNKNOWN -> at.tgm.bozdiev.floodmonitor.proto.WarningLevel.WARNING_LEVEL_UNKNOWN;
        };
    }
    public static WarningLevel warning(at.tgm.bozdiev.floodmonitor.proto.WarningLevel v) {
        return switch (v) {
            case WARNING_LEVEL_NORMAL -> WarningLevel.NORMAL;
            case WARNING_LEVEL_WARNING -> WarningLevel.WARNING;
            case WARNING_LEVEL_CRITICAL -> WarningLevel.CRITICAL;
            case WARNING_LEVEL_UNKNOWN -> WarningLevel.UNKNOWN;
            default -> throw new IllegalArgumentException("warningLevel muss ein konkreter Wert sein");
        };
    }
    public static at.tgm.bozdiev.floodmonitor.proto.StationStatus status(StationStatus v) {
        return switch (v) {
            case ONLINE -> at.tgm.bozdiev.floodmonitor.proto.StationStatus.STATION_STATUS_ONLINE;
            case MAINTENANCE -> at.tgm.bozdiev.floodmonitor.proto.StationStatus.STATION_STATUS_MAINTENANCE;
            case OFFLINE -> at.tgm.bozdiev.floodmonitor.proto.StationStatus.STATION_STATUS_OFFLINE;
        };
    }
    public static at.tgm.bozdiev.floodmonitor.proto.Station station(Station s) {
        return at.tgm.bozdiev.floodmonitor.proto.Station.newBuilder().setId(s.id()).setName(s.name()).setRiver(s.river())
                .setLocation(at.tgm.bozdiev.floodmonitor.proto.Location.newBuilder().setLatitude(s.location().latitude()).setLongitude(s.location().longitude()))
                .setNormalWaterLevel(s.normalWaterLevel()).setWarningWaterLevel(s.warningWaterLevel())
                .setCriticalWaterLevel(s.criticalWaterLevel()).setIsActive(s.active()).build();
    }
    public static at.tgm.bozdiev.floodmonitor.proto.Measurement measurement(Measurement m, WarningLevel level) {
        return at.tgm.bozdiev.floodmonitor.proto.Measurement.newBuilder().setStationId(m.stationId()).setTimestamp(timestamp(m.timestamp()))
                .setWaterLevel(m.waterLevel()).setFlowRate(m.flowRate()).setRainfall(m.rainfall()).setTemperature(m.temperature())
                .setBatteryLevel(m.batteryLevel()).setStatus(status(m.status())).setWarningLevel(warning(level)).build();
    }
    public static at.tgm.bozdiev.floodmonitor.proto.Alert alert(Alert a) {
        Station s = a.station(); Measurement m = a.measurement();
        return at.tgm.bozdiev.floodmonitor.proto.Alert.newBuilder().setStationId(s.id()).setStationName(s.name()).setRiver(s.river())
                .setTimestamp(timestamp(m.timestamp())).setWaterLevel(m.waterLevel()).setCriticalWaterLevel(s.criticalWaterLevel())
                .setWarningLevel(warning(a.level())).setMessage("Wasserstand " + m.waterLevel() + " cm; Warnstufe " + a.level()).build();
    }
}
