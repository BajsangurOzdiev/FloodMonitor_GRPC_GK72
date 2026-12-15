"""Generate Python messages and stubs from the shared, versioned contract."""
from pathlib import Path
import grpc_tools.protoc
import grpc_tools
import sys

root = Path(__file__).resolve().parents[1]
proto = root / "src" / "main" / "proto" / "flood_monitor.proto"
client = Path(__file__).resolve().parent
protobuf_include = Path(grpc_tools.__file__).parent / "_proto"
result = grpc_tools.protoc.main([
    "grpc_tools.protoc", f"-I{proto.parent}", f"-I{protobuf_include}", f"--python_out={client}",
    f"--grpc_python_out={client}", str(proto),
])
if result:
    sys.exit(result)
print("Generated flood_monitor_pb2.py and flood_monitor_pb2_grpc.py")
