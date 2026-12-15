# Arbeitsprotokoll

## 15.12.2026

- Aufgaben-PDF vollständig ausgewertet: sechs RPCs, Python-CLI, automatische Protobuf-Codegenerierung, 15 geforderte Integrationsprüfungen, Cheatsheet und Prompt-/Problemdokumentation.
- Referenz als GK7.1 REST-Projekt identifiziert (Gradle Kotlin DSL, Java/Spring Boot, In-Memory-Repositories, getrennte Model/Service/Controller/Exception-Pakete, JUnit/MockMvc und servicebezogene Tests). Sie ist kein gRPC-Server und enthält keinen Python-Client.
- GK7.2-Projekt eigenständig als Gradle-/Java-gRPC-Anwendung angelegt. Der vorliegende Referenzcode wurde nicht in die neue Lösung kopiert.
- PDF erlaubt `WARNING_LEVEL_UNKNOWN` als fachlichen Zustand und spezifiziert keine Zusatzwarnregel. Umsetzung hält sich an die Pegelschwellen und verwendet 30 Minuten als dokumentierte Veraltungsgrenze.
- JDK 21 und Gradle 9.7.1 genutzt. `clean build` erfolgreich; Protobuf-Code wurde frisch generiert und 18 In-Process-Integrationstests liefen ohne Fehler.
- Python-gRPC-Abhängigkeiten im lokalen Projekt-venv installiert, Python-Client-Stubs aus dem gemeinsamen `.proto` generiert.
- End-to-End-Test gegen Server auf Port 9090 erfolgreich: Stationsliste, neuester Messwert, Historie, Warnungsliste und Python-Serverstream; Client-Deadline beendete den Stream erwartungsgemäß, Server lief weiter.
- Bei der PDF-Extraktion waren manche Umlaute im Terminal-Encoding fehlerhaft; Anforderungen wurden anhand des vollständigen extrahierten Inhalts und der Tabellen/Grenzen ausgewertet.
- Beim ersten Build wurden Domain-/Protobuf-Enum-Kollision und fehlender JUnit-Launcher behoben. Die Python-Protobuf-Generierung brauchte zusätzlich den eingebauten `google/protobuf`-Include-Pfad; Generator-Script ergänzt.
