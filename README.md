# Bozdiev FloodMonitor gRPC

**Autor/Projektbezeichnung:** Bozdiev  
**Aufgabe:** DEZSYS GK7.2 – gRPC FloodMonitor  
**Standardadresse:** `localhost:9090`

Eigenständige Java-gRPC-Erweiterung mit Python-CLI. Die Simulation, Warnberechnung, Speicherung und gRPC-API nutzen denselben Serverprozess und dieselben Daten. Der Python-Client ruft den gRPC-Server direkt auf; REST ist kein Zwischenweg.

## Schnellstart (Windows / PowerShell)

Benötigt werden JDK 21 und Python 3.12. Server und Client in **zwei Terminals** starten.

**Terminal 1 – Projekt-Hauptordner:**

```powershell
.\gradlew.bat clean build
.\gradlew.bat runServer
```

Server auf `localhost:9090` laufen lassen. Beenden mit Ctrl+C.

**Terminal 2 – Python-Client, gestartet aus dem Projekt-Hauptordner:**

```powershell
cd client
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe main.py stations
```

Wenn `py` nicht erkannt wird, Python 3.12 über den [Python Install Manager](https://www.python.org/downloads/windows/) installieren (`winget install 9NQ7512CXL7T -e`), danach `py install 3.12` ausführen. Alternativ `py` durch den vollständigen Pfad zu deiner `python.exe` ersetzen. Python-Stubs sind bereits enthalten; `generate_stubs.py` wird nur nach Änderungen an der `.proto`-Datei benötigt.

### Client-Befehle

Im `client`-Ordner mit `.\.venv\Scripts\python.exe main.py`:

```powershell
.\.venv\Scripts\python.exe main.py stations --river Donau
.\.venv\Scripts\python.exe main.py stations --active false
.\.venv\Scripts\python.exe main.py stations --warning CRITICAL
.\.venv\Scripts\python.exe main.py station ST-001
.\.venv\Scripts\python.exe main.py latest ST-001
.\.venv\Scripts\python.exe main.py history ST-001 --from-time 2026-12-15T10:00:00Z --to-time 2026-12-15T12:00:00Z --limit 20 --warning CRITICAL
.\.venv\Scripts\python.exe main.py alerts --river Donau --warning CRITICAL
.\.venv\Scripts\python.exe main.py subscribe ST-001 --warning WARNING --stream-timeout 12
```

Unary-Aufrufe haben standardmäßig drei Sekunden Deadline (`--timeout` änderbar). Ohne `--stream-timeout` läuft der Stream bis Ctrl+C. Eine Deadline beendet den Client-Stream, nicht den Server.

### Verifiziertes Terminal-Transkript

```text
$ python client/main.py stations
ST-001 | Pegel Linz | Donau | active=True | Warn/Kritisch 450/550 cm
ST-002 | Wehr Steyr | Steyr | active=True | Warn/Kritisch 250/350 cm
ST-003 | Pegel Krems | Donau | active=True | Warn/Kritisch 400/500 cm

$ python client/main.py latest ST-001
ST-001 | 2026-12-15T12:33:27.876114+00:00 | Pegel 315.9 cm | Abfluss 130.3 m^3/s | Regen 1.3 mm/h | Akku 91.3% | ONLINE | NORMAL

$ python client/main.py subscribe ST-001 --stream-timeout 2
Live-Stream aktiv. Abbruch mit Ctrl+C; der Server läuft weiter.
ST-001 | 2026-12-15T12:33:29.863765+00:00 | Pegel 307.1 cm | Abfluss 124.6 m^3/s | Regen 1.2 mm/h | Akku 90.1% | ONLINE | NORMAL
... weitere Live-Werte ...
gRPC DEADLINE_EXCEEDED: Stream removed (Deadline Exceeded)
```

Das Transkript wurde am 15.12.2026 mit einem lokalen Server auf Port 9090 aufgenommen. Für den Stream war das Intervall temporär auf 500 ms gesetzt; die Standardkonfiguration bleibt 5000 ms. Simulationswerte sind daher bei einem erneuten Lauf anders.

## Contract und RPCs

Die versionierte Schnittstelle liegt in `src/main/proto/flood_monitor.proto` (`floodmonitor.v1`). Gradle erzeugt Java-Protobuf-Nachrichten und gRPC-Stubs innerhalb des Builds. Der Build benötigt daher weder manuelle `protoc`-Schritte noch eingecheckte generierte Dateien. Die Feldnummern sind Teil des Drahtformats und bleiben stabil; neue Felder bekommen neue Nummern.

| RPC | Zweck | Typ |
|---|---|---|
| `ListStations` | Fluss, Aktivität (präsenzsensitiv) und Warnstufe | Unary |
| `GetStation` | Station nach ID | Unary |
| `GetLatestMeasurement` | letzter gespeicherter Messwert | Unary |
| `ListMeasurements` | Historie nach Station, Zeitraum, Limit, Warnstufe | Unary |
| `ListAlerts` | aktuelle WARNING-/CRITICAL-Warnungen, Fluss/Warnstufe | Unary |
| `SubscribeMeasurements` | nur neue Messungen, optional Station/Warnstufe | Server-Streaming |

Ein nicht gesetztes optionales `is_active` bedeutet „nicht filtern“; gesetzt auf `false` bedeutet „nur inaktive Stationen“. Nicht gesetztes `limit` nimmt den Standardwert 100; explizit zulässig sind 1 bis 1000. Zeitfenster sind inklusive Grenzen und `from` darf nicht nach `to` liegen. Leere Listen sind gültige Antworten. Leere erforderliche Stations-IDs werden als `INVALID_ARGUMENT` abgelehnt.

## Architektur und Datenmodell

```text
client/main.py (Python blocking unary stub + async stream stub)
                 │ gRPC / HTTP/2 / protobuf
                 ▼
grpc/FloodMonitorGrpcService → mapper/ProtoMapper → service/FloodMonitorService
                                                        │
                       service/WarningService + SimulationService
                                                        │
                                      repository/FloodMonitorRepository
```

Domain (`domain`) bleibt von generierten Transportklassen getrennt. `repository` ist threadsicher; Stationen liegen in Concurrent-Maps und Messungslisten sind copy-on-write. Neue Messungen werden einmal gespeichert und veröffentlichen dasselbe Ereignis an registrierte Subscriber. Die gRPC-Schicht validiert Requests und übersetzt Fehler zentral in gRPC-Statuscodes; Fachlogik bleibt im Service.

`Station`: ID, Name, Fluss, Koordinaten, Normal-/Warn-/kritischer Pegel (cm), aktiv. `Measurement`: Stations-ID, `Instant`, Wasserstand (cm), Durchfluss (m³/s), Niederschlag (mm/h), Temperatur (°C), Akku (%) und technischer Status. Protobuf-Enums haben ein Präfix und einen expliziten `*_UNSPECIFIED=0`-Wert. Dieser technische Default ist nicht dasselbe wie die fachliche Warnstufe `UNKNOWN`.

## Simulation, Warnung und Streaming

Pro Tick wird der Regenwert mit 0,7 fortgeschrieben; mit 15 % Wahrscheinlichkeit kommt ein Ereignis bis 30 mm/h hinzu. Der Pegel bewegt sich zu `Normalpegel + 3 × Regen` mit 20 % Annäherung und ±1 cm Rauschen. Durchfluss folgt `120 × (Pegel / Normalpegel)^1,6`. Temperatur bewegt sich höchstens ±1 °C zwischen −10 und 35 °C; Akku verliert 0,3 Prozentpunkte pro Messung und erhält bei über 15 °C ein Prozent Solarzuladung. Akku unter 15 % setzt `MAINTENANCE`, höchstens 2 % `OFFLINE`. Wasserstand und Akku sind auf ihre gültigen Grenzen begrenzt. Inaktive und offline Stationen erzeugen keine weiteren Messungen.

Warnung wird ausschließlich serverseitig bestimmt: Pegel ab kritischer Schwelle → `CRITICAL`, sonst ab Warnschwelle → `WARNING`, sonst `NORMAL`. Keine oder mehr als 30 Minuten alte Messung → `UNKNOWN`. Es gibt keine zusätzliche Regenwarnregel. Warnungen sind ausschließlich aktuelle, nicht veraltete Messungen mit effektiver Stufe WARNING oder CRITICAL.

Beim Subscribe wird der Subscriber zuerst registriert; danach publizierte Messwerte werden zugestellt. Historie wird nie erneut abgespielt. Ein pro Subscriber begrenzter Puffer (64 Werte) verhindert unbegrenzte Ansammlung. Ist er voll, endet dieser Stream mit `RESOURCE_EXHAUSTED`. `Context`-Cancellation (auch bei Deadline) entfernt die Registrierung und stoppt den Worker. Ausgaben pro Observer sind synchronisiert und nach einem terminalen Callback werden keine weiteren Werte gesendet. Eine inaktive/offline Station kann verbunden bleiben und liefert erst nach Wiederaufnahme neue Werte.

## Fehlercodes und Call-Lifecycle

| Situation | Status |
|---|---|
| Erfolg | `OK` |
| fehlende ID, ungültiger Zeitraum/Filter/Limit | `INVALID_ARGUMENT` |
| Station oder letzter Messwert nicht vorhanden | `NOT_FOUND` |
| Client-Deadline | `DEADLINE_EXCEEDED` |
| Abbruch durch Client | `CANCELLED` / keine weitere Stream-Ausgabe |
| voller Subscriber-Puffer | `RESOURCE_EXHAUSTED` |
| unerwarteter Fehler | `INTERNAL` ohne Stacktrace oder Interna |

Der Server erhält die Deadline über den gRPC-Aufrufkontext; gRPC beendet die RPC bei Ablauf. Die Python CLI setzt für alle Unary-RPCs einen endlichen Timeout. Die Streaming-RPC kann mit Deadline oder explizit durch Ctrl+C gecancelt werden. Kanäle bleiben während des jeweiligen Client-Laufs wiederverwendbar und werden zuverlässig geschlossen.

## Automatisierte Integrationstests

`FloodMonitorGrpcIntegrationTest` testet die generierten Stubs gegen einen In-Process-gRPC-Server (nicht nur direkte Java-Aufrufe). Fixe Testdaten und `Clock.fixed` machen Warn- und Zeitgrenzen deterministisch. Enthalten sind Stationen, NOT_FOUND, Latest, Zeitfilter und ungültiger Bereich, Presence von `is_active`, Warnschwellen, Default-/Grenzlimit, leere Treffer, Streaming mehrerer Messungen, Filterung, Cancellation-Bereinigung, Deadline und Mapper-Timestamp/Enums.

```powershell
./gradlew.bat clean test
```

## REST und gRPC

Die vorherige Übung beantwortete HTTP-Requests mit JSON/XML und war leicht mit Browser-/CLI-Werkzeugen konsumierbar. Diese Erweiterung verwendet einen `.proto`-Vertrag, binäre Protobuf-Nachrichten, generierte mehrsprachige Stubs, HTTP/2 und native Streams. Unary-Aufrufe ähneln einzelnen REST-Abfragen; bei Live-Messungen ersetzt ein offener Server-Stream wiederholtes Polling. Browser-JavaScript kann den nativen gRPC-HTTP/2-Transport nicht direkt wie `fetch` konsumieren; dafür braucht es gRPC-Web mit kompatiblem Proxy oder einen REST-Adapter. gRPC ist nicht immer schneller: Nachrichtenformate, Netzwerklatenz, Nutzlast, Verbindungsmultiplexing, Streaming und Lastprofil müssen bei einem fairen Benchmark berücksichtigt werden.

## Cheatsheet: Fragen der Aufgabenstellung

1. **Was ist gRPC und wie unterscheidet es sich von REST?** gRPC ruft Methoden eines entfernten Service über generierte Stubs auf; REST modelliert üblicherweise Ressourcen und HTTP-Verben/-Statuscodes. gRPC nutzt einen IDL-Vertrag, standardisierte RPC-Typen und Statuscodes. [gRPC Introduction](https://grpc.io/docs/what-is-grpc/introduction/), [Core Concepts](https://grpc.io/docs/what-is-grpc/core-concepts/).
2. **Welche Rolle hat HTTP/2?** Es transportiert gRPC-Aufrufe, ermöglicht Multiplexing auf einer Verbindung und bidirektionale Streams; native gRPC-Web-Aufrufe benötigen Browser-kompatible Anpassung. [gRPC Introduction](https://grpc.io/docs/what-is-grpc/introduction/), [gRPC-Web](https://grpc.io/docs/platforms/web/).
3. **Was sind Protobuf und `.proto`?** Protobuf ist ein kompaktes serialisiertes Nachrichtenformat und `.proto` beschreibt Nachrichten, Feldnummern und Services sprachunabhängig. `protoc` plus Plugin erzeugt Nachrichten und Stub-Schnittstellen. [Proto3 Guide](https://protobuf.dev/programming-guides/proto3/), [gRPC Java code generation](https://grpc.io/docs/languages/java/generated-code/).
4. **Welche Java-Teile entstehen generiert?** Nachrichten, Enums, Serialisierung und `FloodMonitorServiceGrpc` mit Stub-Typen/`ImplBase`; Anwendungscode implementiert Geschäftslogik, Mapping, Validierung und RPC-Methoden. [Generated Code: Java](https://grpc.io/docs/languages/java/generated-code/).
5. **Wie unterscheiden sich die vier RPC-Typen?** Unary: eine Anfrage/eine Antwort. Server-Streaming: eine Anfrage, Antwortfolge. Client-Streaming: Anfragefolge, eine Antwort. Bidirektional: beide Seiten senden Folgen unabhängig und geordnet. [Core Concepts](https://grpc.io/docs/what-is-grpc/core-concepts/).
6. **Warum Feldnummern stabil halten?** Nummern identifizieren Felder im Binärformat. Wiederverwendung ändert die Bedeutung gespeicherter/übertragener Daten und kann Kompatibilität brechen; entfernte Nummern werden reserviert. [Proto3 Guide](https://protobuf.dev/programming-guides/proto3/).
7. **Wie unterscheidet sich nicht gesetzt vom Defaultwert?** Bei impliziter Präsenz ist ein nicht gesetzter bool-Wert gleich `false`; `optional` erzeugt `hasIsActive()` und kann „fehlend“ von ausdrücklich false unterscheiden. [Field Presence](https://protobuf.dev/programming-guides/field_presence/).
8. **gRPC-Statuscodes vs HTTP-Codes?** gRPC liefert einen eigenen Status am Ende jeder RPC (z. B. `NOT_FOUND`, `INVALID_ARGUMENT`, `DEADLINE_EXCEEDED`); diese Codes sind keine HTTP-Statuscodes. [Status Codes](https://grpc.io/docs/guides/status-codes/).
9. **Was sind Deadline und Cancellation?** Eine Deadline begrenzt, wie lange der Client wartet. Cancellation signalisiert, dass das Ergebnis nicht mehr gebraucht wird. Server sollen dadurch gestartete Arbeit stoppen und Stream-Ressourcen bereinigen. [Deadlines](https://grpc.io/docs/guides/deadlines/), [Cancellation](https://grpc.io/docs/guides/cancellation/).
10. **Channel, Stub, Interceptor?** Ein Channel verwaltet die Verbindung zum Ziel; Stub stellt generierte RPC-Methoden bereit; Interceptor ist ein Querschnittshaken für RPCs, etwa Logging, Metadaten oder Fehlerbehandlung. [Core Concepts](https://grpc.io/docs/what-is-grpc/core-concepts/), [Interceptors](https://grpc.io/docs/guides/interceptors/).
11. **Warum Browser nicht native gRPC-API?** Browser-APIs stellen nicht die erforderliche Kontrolle über native HTTP/2-Frames und Trailer bereit. gRPC-Web plus Proxy ist eine Browser-geeignete Variante. [gRPC-Web overview](https://grpc.io/docs/platforms/web/), [gRPC-Web design](https://grpc.io/blog/state-of-grpc-web/).
12. **Was muss bei einer neuen RPC-Methode passieren?** Contract-Version/Felder/RPC ergänzen, Nummern kompatibel halten, generierte APIs beim Build prüfen, Servermethode und Fehler/Mapper ergänzen, Client-Aufruf und Integrationstests schreiben sowie Doku/Beispiele aktualisieren.
13. **Ist gRPC immer schneller oder geeigneter?** Nein. Es hängt von Nutzlast, Serialisierung, Verbindung, Latenz, Clientplattform, Streaming und Auslastung ab. Für faire Aussagen müssen dieselben Daten, Netze, Warm-up-/Messdauer und parallelen Lasten verglichen werden. [Performance Best Practices](https://grpc.io/docs/guides/performance/).

## Projektunterlagen

- `docs/architecture.md`: Modul- und Datenmodellübersicht
- `docs/contract-evolution.md`: rückwärtskompatibles Protobuf-Änderungsbeispiel
- `docs/verification-transcript.md`: echter Client-/Serverlauf
- `docs/work-log.md`: Umsetzungsschritte und während der Arbeit beobachtete Probleme
- `src/main/proto/flood_monitor.proto`: API-Vertrag
- `src/test/java/.../FloodMonitorGrpcIntegrationTest.java`: Integrationstests

Vor der Abgabe: Repository-Link in den Moodle-Kommentar eintragen, einmal Server und Python-CLI gemeinsam starten und ein eigenes Terminalbild/Transkript sichern. Dieser Workspace erzeugt kein GitHub-Repository und lädt nichts extern hoch.
