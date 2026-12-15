# FloodMonitor gRPC

In dieser Aufgabe werden Wasserstände an Messstationen simuliert und über gRPC bereitgestellt. Ein Python-Client kann Messwerte und Warnungen vom Java-Server abrufen.

## Voraussetzungen

- Java 21
- Python 3

## Starten

Im Projektordner in einem Terminal den Server starten:

```powershell
.\gradlew.bat runServer
```

In einem zweiten Terminal den Client starten:

```powershell
cd client
py -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe main.py stations
```

Weitere Client-Befehle:

```powershell
.\.venv\Scripts\python.exe main.py station ST-001
.\.venv\Scripts\python.exe main.py latest ST-001
.\.venv\Scripts\python.exe main.py history ST-001
.\.venv\Scripts\python.exe main.py alerts
.\.venv\Scripts\python.exe main.py subscribe ST-001
```

Server beenden: `Ctrl+C`.

## Build und Tests

Im Projektordner:

```powershell
.\gradlew.bat clean build
```
