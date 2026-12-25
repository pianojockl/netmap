# NetMap Roadmap – Arbeitsauftrag für den nächsten Agenten

Dieses Dokument beschreibt den aktuellen Stand, die Architektur, konkrete
Arbeitspakete und die Abnahmekriterien für die Weiterentwicklung von NetMap.
Die Reihenfolge ist als Empfehlung gedacht: erst Stabilität und Testbarkeit,
dann neue Scan-Funktionen, danach Verlauf/Gerätegedächtnis und UI-Feinschliff.

**Aktueller Stand:** Version `0.3.10` (`versionCode = 13`), **M1 + M2 umgesetzt**
(inkl. Android-17-Berechtigung `ACCESS_LOCAL_NETWORK`, leichtem Geräte-
Fingerprinting und Diagnose-Screen „Netzwerk-Interfaces“). Kein VPN-Sonder-
modus mehr: NetMap nutzt normale System-Sockets.
Der Build (`assembleRelease testDebugUnitTest lintDebug`) ist auf GitHub Actions
grün; es gibt 49 reine JVM-Unit-Tests. Jeder Build auf `main` aktualisiert das
Rolling Release `latest` mit einem minifizierten APK.

---

## 1. Projektüberblick

### Architektur

```
app/src/main/java/org/pianojockl/netmap/
├── MainActivity.kt            # Edge-to-edge, Theme aus AppSettings
├── NetMapApp.kt               # Navigation Compose, Routen, Bottom-Tabs
├── NetMapApplication.kt       # Lazy: Settings, VendorDB, Room-DB, Repository
├── data/
│   ├── NetRepository.kt       # Fassade für Scans, Historie, Dienste
│   ├── history/               # Room: ScanSessionEntity/ScanDeviceEntity, DAO, DB
│   ├── settings/              # SharedPreferences + StateFlow
│   └── vendor/VendorDatabase.kt # lädt assets/oui.tsv (IEEE MA-L)
├── domain/
│   ├── Models.kt              # NetworkSnapshot, DiscoveredDevice, OpenPort, ...
│   ├── IpUtils.kt             # IPv4/CIDR/Range-Parsing, MAC, ARP-Tabelle
│   ├── PortSpec.kt            # Port-Presets, Parser, Service-Namen
│   ├── TracerouteParser.kt    # Parsing der ping-Ausgabe
│   └── NetworkInfoProvider.kt # ConnectivityManager/LinkProperties
├── scan/
│   ├── HostDiscovery.kt       # ICMP/TCP/ARP-Host-Erkennung, Reverse-DNS
│   ├── PortScanner.kt         # TCP-Connect-Scan + Banner-Grab
│   ├── TracerouteRunner.kt    # ping mit steigendem TTL
│   └── NsdScanner.kt          # mDNS/Bonjour über NsdManager
└── ui/
    ├── theme/                 # Catppuccin-inspirierte M3-Farben (Latte/Mocha)
    ├── components/            # Scaffold, BottomBar, DeviceCard, InfoRow, ...
    ├── scan/                  # Start-Tab: Netzübersicht + Scan + Geräteliste
    ├── device/                # Gerätedetail + Port-Scan
    ├── history/               # Scan-Verlauf + Session-Detail
    ├── tools/                 # Tools-Hub, Traceroute, mDNS-Dienste
    └── settings/              # Theme, Standard-Portpreset, About
```

### Wichtige Randbedingungen

- **Kein lokales Android-SDK auf FreeBSD.** Nicht `./gradlew` lokal ausführen.
  Builds, Tests und Lint laufen über GitHub Actions (`.github/workflows/android.yml`).
- Toolchain nicht ohne Grund anheben:
  AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, Compose BOM 2026.12.00, Room 2.8.5,
  `minSdk = 26`, `compileSdk = 37.2`, `targetSdk = 37`.
- KSP-/Room-Einstellungen in `gradle.properties` nicht entfernen
  (`android.disallowKotlinSourceSets=false`, `ksp.incremental=false`,
  `ksp.classloader.cache.processors=false`).
- Room-Schema liegt in `app/schemas/`. Bei Schemaänderungen:
  Migration schreiben, Schema-JSON einchecken und Migrationstest ergänzen.
- UI-Texte immer in `values/strings.xml` **und** `values-de/strings.xml` pflegen.
- Keine Standortberechtigung einführen, solange sie nicht zwingend nötig ist.
- Commits klein halten, nach jedem Arbeitspaket CI grün prüfen und `README.md`
  sowie diese Roadmap aktualisieren.
- Keine Fremd-APKs/Scraping; nur eigene Sockets, System-`ping`, Android-NSD.
- Lizenz bleibt Apache-2.0; neue Bibliotheken in `THIRD_PARTY_NOTICES.md`
  aufnehmen.

---

## 2. Priorisierte Arbeitspakete

### M1 – Stabilität, Netzwerkwechsel und Scan-Qualität (zuerst umsetzen)

**Ziel:** Scans zuverlässiger machen, Netzwerkwechsel automatisch erkennen und
die Scan-Engine testbar machen.

- [x] **Netzwerkwechsel live erkennen**
  - `NetworkInfoProvider` um einen `NetworkCallback` erweitern
    (`ConnectivityManager.registerDefaultNetworkCallback`) und als
    `Flow<NetworkSnapshot>` bereitstellen; in `ScanViewModel` sammeln und
    `network` aktualisieren.
  - Wenn der Nutzer das Ziel nicht manuell geändert hat (wie bisher
    `lastAutoTarget`), das neue erkannte Subnetz automatisch übernehmen.
  - Callback beim Verlassen des ViewModels abmelden.
  - Akzeptanz: WLAN aus/an oder Wechsel zwischen Netzen aktualisiert die
    Netzwerkkarte ohne App-Neustart; ein manuell eingegebenes Ziel bleibt
    erhalten.

- [x] **Multicast-Lock für mDNS**
  - In `NsdScanner.discover()` vor dem Start der Discovery einen
    `WifiManager.MulticastLock` erwerben (`CHANGE_WIFI_MULTICAST_STATE` ist im
    Manifest bereits vorhanden) und in `awaitClose` zuverlässig freigeben.
  - Akzeptanz: Lock wird auch bei Abbruch/Fehler freigegeben; Code kompiliert
    ohne neue Permission.

- [x] **HostDiscovery testbar und schneller machen**
  - Probes hinter eine kleine Schnittstelle ziehen, z. B.
    `HostProbe { suspend fun probe(ip: String): ProbeResult }`, mit einer
    Produktivimplementierung (ICMP/TCP/ARP) und einer Fake-Implementierung für
    Tests.
  - Konfigurierbare Timeouts/Concurrency aus `AppSettings` (siehe M2) oder
    zumindest als Konstruktorparameter beibehalten.
  - Worst-Case für tote Hosts reduzieren: TCP-Probes parallel oder nur 3–4
    Ports abfragen; Gesamt-Scan eines `/24` soll auf typischem WLAN deutlich
    unter 10 s bleiben.
  - Fortschritt zusätzlich um bereits gefundene ARP-Hosts ergänzen; Abbruch
    muss laufende Sockets innerhalb weniger hundert Millisekunden beenden
    (Cancellation sauber propagieren).
  - Unit-Tests: Fake-Probe mit alive/dead/timeout/ARP-only; Fortschrittsreihenfolge,
    Sortierung nach IP, Abbrechen.
  - Akzeptanz: bestehende Funktionen unverändert; neue Tests laufen in CI.

- [x] **ARP-Lesepfad robuster machen**
  - `/proc/net/arp`-Parsing und `ip neigh show`-Fallback in eine testbare
    Funktion mit Parser-Tests auslagern (Beispielzeilen für beide Formate).
  - Auf Android-10+-Geräten mit fehlendem Zugriff darf der Scan nicht fehlschlagen,
    sondern nur ohne MAC/Vendor laufen. Verhalten im UI klarstellen
    (z. B. Badge/„MAC nicht verfügbar“ in Gerätedetails).
  - Akzeptanz: Parser-Tests decken IPv4, ungültige MACs, `0x0`-Flags,
    `lladdr`-Format ab.

- [x] **Aufräumen / kleine Bugs**
  - Unbenutzte Imports und unbenutzte String-Ressourcen entfernen.
  - `runCatching`-Warnungen in `IpUtils.readArpTable` beseitigen.
  - `ServicesViewModel`/`ScanViewModel`: Cancellation-Rennen bereits
    entschärft – bei neuen Jobs beibehalten.
  - `HistoryDetailViewModel`: `CancellationException` nicht in `runCatching`
    verschlucken (explizit weiterwerfen).
  - `DeviceDetailScreen`: sinnvolle Inhaltsbeschreibungen für Icons/Buttons
    prüfen (Accessibility).
  - Akzeptanz: `lintDebug` bleibt grün, keine neuen Warnungen im geänderten Code.

---

### M2 – Scan-Funktionen ausbauen

**Ziel:** Näher an Ning heranreichen und die wichtigsten Alltagsfunktionen
ergänzen, ohne die UI zu überladen.

#### M2.1 UDP-Port-Scan (best effort)

- [x] `UdpScanner` in `scan/` implementieren:
  - `DatagramSocket` verbinden, kleines Probe-Paket senden, kurz auf Antwort
    warten; `PortUnreachableException` bzw. ICMP-Fehler als „geschlossen“
    werten, Timeout als „offen|gefiltert|unbekannt“.
  - Ergebnis-Modell erweitern: `PortScanProtocol { TCP, UDP }` und
    `PortState { OPEN, CLOSED, OPEN_OR_FILTERED, TIMEOUT }` (oder ähnlich).
  - In `PortSpec`/`PortScanner` einen Schalter TCP/UDP vorsehen; UI im
    Gerätedetail als zwei Chips „TCP“ / „UDP“.
  - Klare UI-Hinweise, dass UDP auf Android ohne Root unzuverlässig ist
    (kein ICMP-Feedback garantiert).
- [x] Tests für UDP-Parser/Zustandslogik mit Fake-Sender (keine echten Sockets
  in Unit-Tests).
- Akzeptanz: TCP-Scan bleibt Default und unverändert schnell; UDP-Scan blockiert
  die UI nicht und ist klar als best effort gekennzeichnet.

#### M2.2 Port-Scan-Komfort

- [x] Portbereich-Auswahl erweitern: Presets „Top 20“, „Top 100“, „Web“,
  „Häufig“ plus „1–1024“ und „Voll (1–65535, langsam)“ mit Warnhinweis;
  bestehendes Custom-Feld bleibt.
- [x] Scan-Dauer und Fortschritt (Ports/s) anzeigen; nach Abschluss
  „Erneut scannen“-Button.
- [x] Offene Ports antippbar machen: Port/Host in Zwischenablage kopieren,
  bei HTTP/HTTPS zusätzlich „Im Browser öffnen“ (`http://host:port` bzw.
  `https://...`) anbieten.
- [x] Banner-Erkennung leicht verbessern (HTTP-Statuszeile, SSH-Banner,
  Titel-Tag optional) – rein heuristisch, keine großen HTTP-Bibliotheken.
- [x] `PortSpec.serviceName` bleibt englisch/neutral; falls lokalisiert
  gewünscht, Mapping in UI-Schicht statt im Domain-Objekt.
- Akzeptanz: Port-Scan bricht sauber ab, Ergebnisliste bleibt sortiert,
  keine UI-Freezes; Tests für Presets/Validierung erweitert.

#### M2.3 Geräte-Details und Ping/WoL

- [x] **Ping-Test:** Button im Gerätedetail, der 4–5 ICMP/TCP-Probes ausführt
  und Min/Mittel/Max-Latenz sowie Paketverlust anzeigt. Ergebnis als
  `PingSummary` im State; kein Root nötig (System-`ping` oder
  `InetAddress.isReachable` mit Zeitmessung).
- [x] **Wake-on-LAN:** wenn MAC vorhanden, Magic Packet per UDP-Broadcast an
  Port 9 senden (`DatagramSocket` mit Broadcast erlauben). Button „Aufwecken“
  mit Bestätigung/Toast; nur im lokalen Netz sinnvoll. Keine neue Permission
  nötig.
- [x] Kopier-Aktionen für IP, MAC, Hostname (Clipboard + Snackbar/Toast) und
  optional „Host kopieren“ im Traceroute.
- [x] Akzeptanz: Aktionen funktionieren offline, Fehler werden freundlich
  angezeigt, keine Abstürze bei fehlender MAC.

#### M2.4 Traceroute verbessern

- [x] Einstellbare Parameter in der UI: Max. Hops (Standard 30) und Timeout
  (Standard 1 s), z. B. als kleine Auswahl/Chips.
- [x] 3 Probes pro Hop oder optional „genauer“ (mehrere RTTs pro Hop)
  anbieten; Ergebnisanzeige entsprechend (IP, Hostname, min/avg RTT).
- [x] Ergebnis teilen/kopieren (Textform), Abbrechen sauber halten.
- [x] Parser-Tests für weitere Ping-Varianten (toybox/iputils, `time<1 ms`,
  `Destination Host Unreachable`, IPv6-Fehlerfälle) ergänzen.
- [x] Akzeptanz: bestehende manuelle Zielübergabe aus Gerätedetail bleibt;
  Traceroute zeigt bei ICMP-Blockade weiterhin Timeouts ohne Crash.

#### M2.5 mDNS/NSD erweitern

- [x] Dynamische Diensttypen-Erkennung via `_services._dns-sd._udp` versuchen
  und gefundene Typen zusätzlich zu den bekannten Typen abfragen (Limit auf
  z. B. 20 Typen, Duplikate vermeiden).
- [x] Dienstaktionen: Host/Adresse kopieren, bei `_http._tcp`/`_https._tcp`
  URL im Browser öffnen (`http://host:port`), optional `_ssh._tcp` als
  Hinweis anzeigen.
- [ ] „Dienste speichern“ im Verlauf? Optional erst mit M3 (Persistenz) lösen.
- [x] Akzeptanz: Multicast-Lock aus M1 aktiv; Dienste erscheinen dedupliziert;
  Discovery stoppt zuverlässig.

---

### M3 – Verlauf, Gerätegedächtnis und Datenexport

**Ziel:** NetMap über einzelne Scans hinaus nützlich machen.

#### M3.1 Geräte-Inventar (Room-Schema v2)

- [ ] Neue Tabelle `devices` (oder `known_devices`) mit:
  - `mac` als fachlicher Schlüssel (falls vorhanden) bzw. `ip` als Fallback,
  - `customName`, `notes`, `favorite` (Boolean), `vendor`, `hostname`,
    `lastSeenAt`, `lastKnownIp`, optional `openPorts`.
  - Verknüpfung zu Scan-Sessions optional über bestehende `scan_devices`.
- [ ] Migration `1 → 2` schreiben, Schema-JSON `2.json` einchecken,
  Migrationstest mit Robolectric (wie in `legomanager`:
  `room-testing`, `androidx.test:core`, `androidx.test.ext:junit`).
- [ ] Beim Scan gefundene Geräte automatisch mit Inventar abgleichen:
  bekannte Geräte mit Namen anzeigen, neue Geräte mit „Neu“-Badge.
- [ ] UI:
  - Gerätedetail: Name/Notiz bearbeiten, Favorit umschalten.
  - Geräteliste im Scan und Verlauf: Favoriten-/Namensanzeige.
  - Optional eigener Reiter „Geräte“ oder Filter im Verlauf; Navigation nicht
    überladen (Bottom-Bar hat bereits 4 Tabs).
- [ ] Akzeptanz: Inventar überlebt App-Neustart; Migrationstest grün;
  bestehende Sessions bleiben lesbar.

#### M3.2 Verlaufskomfort

- [ ] Sessions filtern/suchen (Netzwerk, Datum) und nach Datum/Geräteanzahl
  sortieren.
- [ ] Scan-Vergleich: zwei Sessions auswählen → neue Geräte, verschwundene
  Geräte, bekannte Geräte mit geänderten Ports/MACs.
- [ ] Export via Storage Access Framework:
  - Scan oder gesamten Verlauf als JSON (versioniert) und CSV exportieren,
  - Import/Backup von Verlauf + Einstellungen + Geräte-Inventar
    (versioniertes JSON, Fehlerfälle abfangen).
- [ ] Auto-Bereinigung in Einstellungen: „Verlauf behalten: 10/25/50/alle“.
- [ ] Akzeptanz: Export/Import-Roundtrip per Unit-Test (JSON-Serialisierung;
  ggf. kotlinx.serialization wie in `legomanager` ergänzen); keine Daten
  verlassen das Gerät ungefragt.

#### M3.3 Einstellungen erweitern

- [ ] Scan-Defaults: Timeout/Concurrency (falls M1 einbaut), Standard-Portpreset
  (bereits vorhanden), optional „ARP/MAC anzeigen“.
- [ ] Verlauf behalten (siehe M3.2).
- [ ] Theme: optional weitere Catppuccin-Varianten (Frappé/Macchiato) oder
  Akzentfarbe – nur wenn Aufwand klein bleibt.
- [ ] Backup/Restore-Einstieg in den Einstellungen (M3.2).
- [ ] Akzeptanz: alle neuen Einstellungen überleben Neustart und sind in
  `values` + `values-de` übersetzt.

---

### M4 – UI/UX, Barrierefreiheit und Adaptive Layouts

**Ziel:** „Schöneres Interface“ konsequent weitertragen.

- [ ] **Adaptive Navigation:** Auf breiten Screens (Tablet/Landscape) statt
  Bottom-Bar eine `NavigationRail` verwenden (Breakpoint z. B. 600 dp,
  `WindowSizeClass` oder `BoxWithConstraints`); Hauptinhalte zentriert mit
  max. Breite.
- [ ] **Scan-Erlebnis:**
  - Laufzeit/ETA neben dem Fortschritt anzeigen.
  - Scan-Zusammenfassung nach Abschluss (Dauer, gefundene Geräte, neue Geräte).
  - Optional: Screen-on während des Scans (`keepScreenOn`), Hinweis auf
    Vordergrund-Betrieb, falls der Nutzer die App verlässt.
  - Pull-to-refresh auf Netzwerkkarte/Verlauf, falls Compose-M3-API stabil
    verfügbar ist.
- [ ] **Leere Zustände & Fehlermeldungen:** verständliche Hinweise statt
  roher Exception-Messages (z. B. „Netzwerk nicht erreichbar“, „Keine
  Berechtigung“); Mapper von Exception zu String-Ressource.
- [ ] **Barrierefreiheit:** alle interaktiven Icons mit sinnvoller
  `contentDescription`, Touch-Ziele ≥ 48 dp, ausreichende Kontraste im Hell-
  und Dunkelmodus (Catppuccin-Palette prüfen), TalkBack-Fokusreihenfolge.
- [ ] **Kleinigkeiten:** Port-/Gerät-Karten antippen mit Feedback
  (Ripple/Animation), konsistente Abstände, keine unnötigen Recomposition-
  Quellen (stabile Keys in Listen sind vorhanden).
- [ ] Akzeptanz: Layout auf Phone (Portrait/Landscape) und Tablet-Cutoff
  nutzbar; `lintDebug` grün; Screenshots/Beschreibung in README aktualisieren
  (falls möglich).

---

### M5 – Qualität, Tests und Release-Prozess

- [ ] **Testinfrastruktur erweitern:**
  - `kotlinx-coroutines-test` für ViewModel-Tests.
  - Fakes für `HostProbe`, `PortConnector`/`PortScanner`, `UdpSender`,
    `Clock`/Zeitmessung.
  - Tests für: `ScanViewModel` (Start/Fortschritt/Abbruch/Fehler/Netzwechsel),
    `DeviceDetailViewModel` (Preset/Custom-Fehler/Portscan/Abbruch),
    `TracerouteViewModel`, `ServicesViewModel`, `HistoryViewModel`.
  - Repository-Tests mit Fake-DAO; Room-Migrationstest ab Schema v2
    (Robolectric).
  - Optional Compose-UI-Tests für zentrale Screens (Robolectric/Compose UI
    test), sofern der Aufwand den Nutzen nicht sprengt.
- [ ] **CI erweitern:**
  - Room-Schemas als Artefakt hochladen (wie `legomanager`).
  - `assembleRelease` zusätzlich prüfen (R8/ProGuard), sobald neue
    Reflective-Abhängigkeiten dazukommen.
  - Bei Tags `v*` Release weiterhin automatisch anlegen; Rolling Release
    `latest` auf `main` optional ergänzen, dann APK-Download-Link in README.
- [ ] **Release-Prozess:**
  - Bei Features `versionCode` erhöhen und `versionName` bumpen
    (`0.2.0`, `0.3.0`, …), Tag `vX.Y.Z` pushen.
  - `README.md`-Featureliste, Toolchain und Testanzahl aktualisieren.
- [ ] Akzeptanz: CI grün, Testabdeckung der Kernlogik deutlich erhöht,
  Release per Tag installierbar.

---

## 3. Bekannte Einschränkungen / technische Schulden

Diese Punkte sind keine akuten Bugs, sollten aber bei Gelegenheit aufgeräumt
werden:

- **OUI-Daten:** `assets/oui.tsv` wurde einmalig aus der IEEE-MA-L-CSV erzeugt.
  Es gibt noch kein Skript im Repo zum Aktualisieren. Vorschlag:
  `tools/build_oui.py` (Download/Parse -> `app/src/main/assets/oui.tsv`,
  optional MA-M/MA-S ergänzen) plus Hinweis in README; keine Netzwerkabhängigkeit
  zur Laufzeit.
- **HostDiscovery:** ARP-Tabelle ist auf neueren Android-Versionen teils
  gesperrt; Geräte, die weder ICMP noch TCP beantworten und keinen lesbaren
  ARP-Eintrag haben, können fehlen. Im UI/README transparent halten.
- **Traceroute:** System-`ping` unterscheidet sich je nach Hersteller
  (`-W`/`-t`-Semantik); aktuelle Implementierung ist getestet für übliche
  toybox/iputils-Varianten, sollte bei neuen Geräte-Reports erweitert werden.
- **NSD:** viele parallele Discovery-Listener können auf manchen Geräten
  fehlschlagen; dynamische Typen-Erkennung (M2.5) und Fehler-Reporting pro Typ
  wären robuster.
- **UDP:** ohne Root kein zuverlässiges ICMP-Feedback; als „best effort“
  kennzeichnen.
- **Persistenz:** `HistoryDatabase` v1 hat noch keine Migration; ab v2 strikt
  Migrationen + Schema-JSON + Tests pflegen.
- **Zielvalidierung:** max. 1024 Hosts pro Scan ist bewusst begrenzt; falls
  größere Netze gewünscht sind, Warnung + chunked Scan mit Fortschritt und
  Abbruchmöglichkeit entwerfen, statt das Limit einfach zu erhöhen.
- **Keine Standortberechtigung:** SSID-Anzeige ist deshalb bewusst nicht
  enthalten. Nur mit klarer Begründung und Opt-in ergänzen.
- **Lokalisierung:** Service-Namen in `PortSpec` sind englisch; UI-Texte sind
  Deutsch/Englisch. Bei neuen Strings immer beide Dateien pflegen.

---

## 4. Empfohlene Reihenfolge für den umsetzenden Agenten

1. **M1 komplett** (Netzwechsel, Multicast-Lock, HostDiscovery-Refactoring +
   Tests, Aufräumen) – geringes Risiko, hoher Nutzen.
2. **M5-Testinfrastruktur** direkt danach mitziehen (ViewModel-/DAO-Fakes),
   damit M2/M3 nicht ungetestet bleiben.
3. **M2.1 + M2.2** (UDP best effort, Port-Scan-Komfort) oder **M2.3**
   (Ping/WoL) – je nach gewünschtem Fokus; beides sind sichtbare
   Alltagsfeatures.
4. **M3** (Geräte-Inventar + Verlaufsexport) mit sauberer Room-Migration.
5. **M2.4 + M2.5** (Traceroute/mDNS-Feinschliff).
6. **M4** (Adaptive Layouts, Accessibility, UI-Politur).
7. Release vorbereiten: Version bumpen, README/Roadmap aktualisieren, Tag
   `vX.Y.Z` pushen, CI-Release prüfen.

### Definition of Done für jedes Arbeitspaket

- [ ] Funktion auf Gerät/Emulator nachvollziehbar umgesetzt (oder bei
      UI-losen Paketen durch Tests abgedeckt).
- [ ] Neue Logik durch JVM-Unit-Tests abgedeckt; bei Room-Änderungen
      Migrationstest.
- [ ] `./gradlew assembleDebug testDebugUnitTest lintDebug` über CI grün.
- [ ] Strings in `values/strings.xml` und `values-de/strings.xml`.
- [ ] README/THIRD_PARTY_NOTICES bei Bedarf aktualisiert; diese Roadmap
      abgehakt.
- [ ] Keine neuen Berechtigungen ohne zwingenden Grund und ohne Doku.
- [ ] Kleine, nachvollziehbare Commits; keine Build-Artefakte/Keystores im Git.
