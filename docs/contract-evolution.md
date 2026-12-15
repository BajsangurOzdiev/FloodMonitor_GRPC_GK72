# Rückwärtskompatible Contract-Erweiterung

Beispiel: eine Station erhält künftig die optionale Textinformation ihrer Firmware. Bestehende Felder behalten ihre Nummern; das neue Feld bekommt eine neue Nummer:

```proto
message Station {
  string id = 1;
  string name = 2;
  // Bestehende Nummern 3 bis 8 bleiben unverändert.
  optional string firmware_version = 9;
}
```

Ein neuer Server kann die Firmware mitsenden. Ein alter Client ignoriert unbekannte Protobuf-Felder und kann die bisherigen Felder weiter lesen. Ein neuer Client unterscheidet durch `optional` eine fehlende Firmwareangabe von einem explizit leeren String.

Die Erweiterung ist kompatibel, solange Feldnummer 9 zuvor nicht verwendet wurde und die vorhandene RPC-Signatur/Nachrichten nicht inkompatibel umgebaut werden. Wird ein Feld später entfernt, wird seine Nummer `reserved 9;` (und idealerweise auch sein Feldname), damit sie nie versehentlich wiederverwendet wird. Dieser Schritt demonstriert eine kompatible Contract-Evolution, ist aber keine zusätzliche Änderung am Laufzeitvertrag dieses Projekts.

Referenz: [Protocol Buffers Proto3 Guide – Field Numbers](https://protobuf.dev/programming-guides/proto3/).
