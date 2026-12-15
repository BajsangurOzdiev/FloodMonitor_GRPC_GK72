# Verifikation: Client-Server-Transkript

Aufgenommen am 15.12.2026 mit lokalem Java-Server (`localhost:9090`) und generierten Python-Stubs. Unary-Aufrufe liefen mit drei Sekunden Client-Deadline, der Stream mit zwei Sekunden Deadline. Für diesen Lauf war das Simulationsintervall temporär 500 ms.

```text
$ python client/main.py stations
ST-001 | Pegel Linz | Donau | active=True | Warn/Kritisch 450/550 cm
ST-002 | Wehr Steyr | Steyr | active=True | Warn/Kritisch 250/350 cm
ST-003 | Pegel Krems | Donau | active=True | Warn/Kritisch 400/500 cm

$ python client/main.py latest ST-001
ST-001 | 2026-12-15T12:33:27.876114+00:00 | Pegel 315.9 cm | Abfluss 130.3 m^3/s | Regen 1.3 mm/h | Akku 91.3% | ONLINE | NORMAL

$ python client/main.py history ST-001 --limit 3
ST-001 | 2026-12-15T12:33:27.876114+00:00 | Pegel 315.9 cm | Abfluss 130.3 m^3/s | Regen 1.3 mm/h | Akku 91.3% | ONLINE | NORMAL
ST-001 | 2026-12-15T12:33:28.377433+00:00 | Pegel 312.4 cm | Abfluss 128.0 m^3/s | Regen 0.9 mm/h | Akku 91.0% | ONLINE | NORMAL

$ python client/main.py subscribe ST-001 --stream-timeout 2
Live-Stream aktiv. Abbruch mit Ctrl+C; der Server läuft weiter.
ST-001 | 2026-12-15T12:33:29.863765+00:00 | Pegel 307.1 cm | Abfluss 124.6 m^3/s | Regen 1.2 mm/h | Akku 90.1% | ONLINE | NORMAL
ST-001 | 2026-12-15T12:33:30.364988+00:00 | Pegel 307.0 cm | Abfluss 124.5 m^3/s | Regen 0.9 mm/h | Akku 89.8% | ONLINE | NORMAL
ST-001 | 2026-12-15T12:33:30.870816+00:00 | Pegel 305.2 cm | Abfluss 123.4 m^3/s | Regen 0.6 mm/h | Akku 89.5% | ONLINE | NORMAL
ST-001 | 2026-12-15T12:33:31.376676+00:00 | Pegel 305.1 cm | Abfluss 123.3 m^3/s | Regen 0.4 mm/h | Akku 90.2% | ONLINE | NORMAL
gRPC DEADLINE_EXCEEDED: Stream removed (Deadline Exceeded)
```

`alerts` lief ebenfalls erfolgreich und gab mit diesen simulierten Normalwerten eine leere Liste aus. Die Werte hängen vom Zufallsgenerator und dem Aufnahmezeitpunkt ab. Der simulierte Lauf wurde danach beendet; die Stream-Deadline ließ den Server weiterlaufen.
