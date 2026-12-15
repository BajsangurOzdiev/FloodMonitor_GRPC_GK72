# Architektur und Datenmodell

- **Domain:** eigenständige Java-Records und Enums, frei von Protobuf-Abhängigkeiten.
- **Repository:** threadsichere gemeinsame In-Memory-Speicherung; neuer Messwert wird einmal gespeichert und anschließend publiziert.
- **Service:** Stations-/Messwertfilter, Zeitraum-/Limitvalidierung, Warnungen und Simulation.
- **Contract:** `src/main/proto/flood_monitor.proto`, package `floodmonitor.v1`; Gradle generiert Nachrichtentypen und Java-Service-API.
- **Mapper:** Zeitstempel, Stations-/Messwertfelder und Enum-Präfixe zwischen Domain und Transport.
- **gRPC-Implementierung:** Validiert Eingaben, delegiert Geschäftsoperationen, ordnet Fehler den Statuscodes zu und verwaltet Live-Subscriber.
- **Python-Client:** blocking stub für Unary-Aufrufe, `grpc.aio` für Streaming; nutzt generierte Nachrichten aus demselben `.proto`.

Die Domain-Warnstufe `UNKNOWN` bedeutet „keine hinreichend aktuelle Messung“. `WARNING_LEVEL_UNSPECIFIED` ist nur der Proto3-Nullwert und darf nicht als Domainzustand interpretiert werden. Das optionale bool-Feld `is_active` verwendet Präsenz, damit fehlender Filter und Filterwert `false` verschiedene Requests sind. Timestamp-Felder verwenden `google.protobuf.Timestamp`; Grenzwerte im Zeitraum sind inklusive.

Warnstufen basieren auf den Pegelschwellwerten; eine Messung älter als 30 Minuten gilt als unbekannt. Für aktuelle Warnungen werden veraltete Messungen ausgeschlossen. Die Simulation ist pro Serverprozess einmal aktiv und verwendet für jeden nächsten Messwert den vorherigen gespeicherten Wert.
