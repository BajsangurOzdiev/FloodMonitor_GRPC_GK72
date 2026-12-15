package at.tgm.bozdiev.floodmonitor.domain;
public record Station(String id, String name, String river, Location location,
                      double normalWaterLevel, double warningWaterLevel,
                      double criticalWaterLevel, boolean active) { }
