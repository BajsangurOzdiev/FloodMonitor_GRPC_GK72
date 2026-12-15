"""Command line client: unary RPCs use a blocking stub; live data uses grpc.aio."""
import argparse
import asyncio
from datetime import datetime, timezone
import grpc
import flood_monitor_pb2 as pb
import flood_monitor_pb2_grpc as rpc


def timestamp(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00")).astimezone(timezone.utc)


def show_measurement(m):
    print(f"{m.station_id} | {m.timestamp.ToDatetime(tzinfo=timezone.utc).isoformat()} | "
          f"Pegel {m.water_level:.1f} cm | Abfluss {m.flow_rate:.1f} m^3/s | "
          f"Regen {m.rainfall:.1f} mm/h | Akku {m.battery_level:.1f}% | "
          f"{pb.StationStatus.Name(m.status).removeprefix('STATION_STATUS_')} | "
          f"{pb.WarningLevel.Name(m.warning_level).removeprefix('WARNING_LEVEL_')}")


def run_unary(args):
    with grpc.insecure_channel(args.target) as channel:
        stub = rpc.FloodMonitorServiceStub(channel)
        try:
            if args.command == "stations":
                req = pb.ListStationsRequest(river=args.river or "")
                if args.active is not None:
                    req.is_active = args.active
                if args.warning:
                    req.warning_level = pb.WarningLevel.Value("WARNING_LEVEL_" + args.warning)
                for s in stub.ListStations(req, timeout=args.timeout).stations:
                    print(f"{s.id} | {s.name} | {s.river} | active={s.is_active} | "
                          f"Warn/Kritisch {s.warning_water_level:.0f}/{s.critical_water_level:.0f} cm")
            elif args.command == "station":
                s = stub.GetStation(pb.GetStationRequest(station_id=args.station_id), timeout=args.timeout)
                print(f"{s.id}: {s.name}, {s.river}, active={s.is_active}, "
                      f"Pegel normal/warn/kritisch {s.normal_water_level}/{s.warning_water_level}/{s.critical_water_level} cm")
            elif args.command == "latest":
                show_measurement(stub.GetLatestMeasurement(pb.GetLatestMeasurementRequest(station_id=args.station_id), timeout=args.timeout))
            elif args.command == "history":
                req = pb.ListMeasurementsRequest(station_id=args.station_id)
                if args.limit is not None:
                    req.limit = args.limit
                if args.from_time:
                    getattr(req, "from").CopyFrom(_timestamp_proto(args.from_time))
                if args.to_time:
                    req.to.CopyFrom(_timestamp_proto(args.to_time))
                if args.warning:
                    req.warning_level = pb.WarningLevel.Value("WARNING_LEVEL_" + args.warning)
                for measurement in stub.ListMeasurements(req, timeout=args.timeout).measurements:
                    show_measurement(measurement)
            elif args.command == "alerts":
                req = pb.ListAlertsRequest(river=args.river or "")
                if args.warning:
                    req.warning_level = pb.WarningLevel.Value("WARNING_LEVEL_" + args.warning)
                for a in stub.ListAlerts(req, timeout=args.timeout).alerts:
                    print(f"{a.station_id} {a.river} {pb.WarningLevel.Name(a.warning_level)}: {a.message}")
        except grpc.RpcError as exc:
            print(f"gRPC {exc.code().name}: {exc.details()}")
            raise SystemExit(2) from exc


def _timestamp_proto(value):
    from google.protobuf.timestamp_pb2 import Timestamp
    result = Timestamp()
    result.FromDatetime(timestamp(value))
    return result


async def run_subscription(args):
    channel = grpc.aio.insecure_channel(args.target)
    try:
        stub = rpc.FloodMonitorServiceStub(channel)
        request = pb.SubscribeMeasurementsRequest(station_id=args.station_id)
        if args.warning:
            request.warning_level = pb.WarningLevel.Value("WARNING_LEVEL_" + args.warning)
        call = stub.SubscribeMeasurements(request, timeout=args.stream_timeout)
        print("Live-Stream aktiv. Abbruch mit Ctrl+C; der Server läuft weiter.")
        async for measurement in call:
            show_measurement(measurement)
    except grpc.aio.AioRpcError as exc:
        print(f"gRPC {exc.code().name}: {exc.details()}")
    finally:
        await channel.close()


def main():
    parser = argparse.ArgumentParser(description="Bozdiev FloodMonitor gRPC client")
    parser.add_argument("--target", default="localhost:9090")
    commands = parser.add_subparsers(dest="command", required=True)
    stations = commands.add_parser("stations"); stations.add_argument("--river"); stations.add_argument("--active", type=lambda v: v.lower() == "true", choices=[True, False]); stations.add_argument("--warning", choices=["NORMAL", "WARNING", "CRITICAL", "UNKNOWN"]); stations.add_argument("--timeout", type=float, default=3.0)
    for name in ("station", "latest"):
        cmd = commands.add_parser(name); cmd.add_argument("station_id"); cmd.add_argument("--timeout", type=float, default=3.0)
    history = commands.add_parser("history"); history.add_argument("station_id"); history.add_argument("--from-time"); history.add_argument("--to-time"); history.add_argument("--limit", type=int); history.add_argument("--warning", choices=["NORMAL", "WARNING", "CRITICAL", "UNKNOWN"]); history.add_argument("--timeout", type=float, default=3.0)
    alerts = commands.add_parser("alerts"); alerts.add_argument("--river"); alerts.add_argument("--warning", choices=["NORMAL", "WARNING", "CRITICAL", "UNKNOWN"]); alerts.add_argument("--timeout", type=float, default=3.0)
    stream = commands.add_parser("subscribe"); stream.add_argument("station_id"); stream.add_argument("--warning", choices=["NORMAL", "WARNING", "CRITICAL", "UNKNOWN"]); stream.add_argument("--stream-timeout", type=float, help="Deadline in Sekunden; ohne Wert bis Ctrl+C")
    args = parser.parse_args()
    if args.command == "subscribe":
        try: asyncio.run(run_subscription(args))
        except KeyboardInterrupt: print("Stream vom Client abgebrochen.")
    else:
        run_unary(args)


if __name__ == "__main__":
    main()
