# NetMap

NetMap ist ein lokaler Netzwerk-Scanner für Android (Kotlin, Jetpack Compose,
Material 3) – inspiriert von [Ning](https://github.com/csicar/Ning), aber mit
modernerem Interface und zusätzlichen Werkzeugen wie Traceroute und
benutzerdefinierten Netzwerk-Scans.

## Features

- **Netzwerk-Übersicht:** zeigt Verbindungstyp, lokale IPv4-Adresse, Subnetz,
  Gateway und DNS-Server des aktiven Netzwerks.
- **Netzwerk-Scan für selbst gewählte Netze:** CIDR (`192.168.1.0/24`),
  IP-Bereiche (`192.168.1.10-50` oder `192.168.1.10-192.168.1.50`) oder
  einzelne IPs; maximal 1024 Hosts pro Scan.
- **Host-Erkennung:** kombiniert ICMP/TCP-Erreichbarkeit (`InetAddress`),
  kurze TCP-Verbindungstests auf häufige Ports und die ARP-Tabelle
  (`/proc/net/arp` bzw. `ip neigh`). Fortschritt und gefundene Geräte
  erscheinen live.
- **Geräte-Details:** Hostname (Reverse-DNS), MAC-Adresse, Hersteller über
  eine gebündelte IEEE-OUI-Datenbank (`oui.tsv`, MA-L), Latenz und bereits
  erkannte offene Ports.
- **Port-Scan (TCP + UDP best effort):** Voreinstellungen (Top 20, Top 100,
  Web, Häufig, 1–1024, Alle 1–65535) oder eigene Portliste inkl. Bereichen
  (`22,80,443,8000-8100`), paralleler Worker-Pool mit Service-Namen,
  Fortschritt/Dauer/Rate und optionalem Banner-Grab (HTTP-Status/Server,
  SSH u. a.). UDP zeigt offene Ports sowie eine Best-Effort-Zusammenfassung
  (offen/gefiltert/geschlossen/unklar) und ist auf 1024 Ports begrenzt.
- **Port-Aktionen:** Offene Ports antippen → Port/Host kopieren, bei
  HTTP/HTTPS im Browser öffnen.
- **Geräte-Tools:** Ping-Test (5 Probes mit Min/Ø/Max und Paketverlust),
  Wake-on-LAN per Magic Packet an die MAC-Adresse, Kopieraktionen für
  IP/MAC/Hostname. Leichtes Fingerprinting (Hostname-Muster, offene Ports,
  HTTP/SSH/TLS-Banner) liefert eine Hersteller-/Geräte-Schätzung, wenn wie
  ab Android 10 die ARP-/MAC-Tabelle gesperrt ist.
- **Traceroute:** Hop-für-Hop-Verfolgung per System-`ping` mit steigendem TTL
  (kein Root nötig), einstellbaren Max-Hops/Timeout, optional 3 Probes pro
  Hop (Min/Ø-RTT), Reverse-DNS sowie Kopieren/Teilen des Ergebnisses.
- **Netzwerkdienste:** mDNS-/Bonjour-Erkennung über Android NSD für gängige
  sowie dynamisch gefundene Diensttypen (`_services._dns-sd._udp`),
  dedupliziert; Host/Adresse kopieren und HTTP/HTTPS-Dienste im Browser
  öffnen.
- **Interface-Auswahl:** Auf dem Scan-Bildschirm kann zwischen den
  verfügbaren Android-Netzen/Interfaces (z. B. `WLAN · wlan0` oder
  `VPN · tun1`) gewählt werden; während des Scans werden die Sockets an das
  gewählte Interface gebunden, der Zielbereich wird passend übernommen.
- **Netzwerk-Interfaces:** Diagnose-Screen unter Tools mit aktivem Netzwerk
  für NetMap, allen Android-Netzen (`ConnectivityManager`) und allen
  OS-Interfaces (`wlan0`, `tun0`, `rmnet*`, `lo`, …) inkl. Adressen, Gateway,
  DNS, Routen, MTU, eigener MAC und Flags; kopier-/teilbar.
- **Scan-Verlauf:** abgeschlossene Scans werden lokal in Room gespeichert,
  können angesehen, einzeln gelöscht oder komplett geleert werden.
- **Design:** Catppuccin-inspiriertes Hell-/Dunkel-Design (System, Hell,
  Dunkel), Deutsch und Englisch, kompakte Karten-Oberfläche.

## Berechtigungen

- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`: Netzwerkinfos,
  Sockets und Ping.
- `CHANGE_WIFI_MULTICAST_STATE`: mDNS-/NSD-Erkennung.
- `ACCESS_LOCAL_NETWORK` (Android 17+, Runtime-Berechtigung in der Gruppe
  **Geräte in der Nähe**) bzw. `NEARBY_WIFI_DEVICES` (Android 13–16, mit
  `neverForLocation`): Android 17 blockiert lokale Netzwerkverbindungen ohne
  diese Berechtigung. Die App zeigt beim ersten Start eine Karte zum Erteilen
  bzw. öffnet die App-Einstellungen, falls die Berechtigung abgelehnt wurde.

Es werden keine Standortberechtigungen und keine externen Dienste benötigt.
Alle Scan-Ergebnisse bleiben lokal auf dem Gerät.

> Bitte nur Netzwerke scannen, die dir gehören oder für die du eine
> Berechtigung hast.

## APK herunterladen

Nach jedem grünen Build auf `main` wird ein minifizierter Release-Build
(R8 + Resource-Shrinking) als Rolling Release `latest` aktualisiert:

**[netmap.apk herunterladen](https://github.com/pianojockl/netmap/releases/download/latest/netmap.apk)**

- Signiert mit dem CI-Debug-Keystore, damit Test-APKs über bestehende
  Installationen aktualisieren.
- Versioniertes APK und `mapping.txt.gz` liegen ebenfalls im Release.
- Installation: Datei aufs Gerät kopieren und öffnen, oder
  `adb install -r netmap.apk`.

## Bauen und Installieren

Da auf FreeBSD kein Android-SDK installiert ist, laufen Builds, Tests und Lint
über GitHub Actions (`assembleRelease testDebugUnitTest lintDebug`).

- Jeder Build auf `main` erzeugt das Workflow-Artefakt `netmap-apk` mit
  versioniertem APK, `netmap.apk` und `mapping.txt.gz` und aktualisiert das
  Rolling Release `latest`.
- Tags (`v*`) erzeugen ein versioniertes GitHub-Release mit denselben Assets.

Lokal auf einem Rechner mit Android-SDK:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Toolchain: AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, Compose BOM 2026.12.00,
Room 2.8.5, `minSdk = 26`, `compileSdk = 37.2` / `targetSdk = 37`.

### Tests

JVM-Unit-Tests decken ab:

- IPv4-/CIDR-/Bereichs-Parsing und MAC-Normalisierung (`IpUtilsTest`)
- Portlisten- und Preset-Parsing (`PortSpecTest`)
- Traceroute-Ausgaben des System-Pings (`TracerouteParserTest`)
- ARP-Tabellen-Parsing (`/proc/net/arp` und `ip neigh`, `ArpTableTest`)
- Host-Erkennung mit Fake-Probes, ARP-Anreicherung und Abbruch (`HostDiscoveryTest`)
- Verifikation von Hosts und Port-Protokollen (`HostVerifierTest`)
- Hostname-/Port-/Banner-Fingerprinting (`DeviceFingerprinterTest`)
- Interface-Diagnoseformat (`NetworkInterfacesFormatterTest`)
- UDP-Scan-Zustände und Fortschritt (`UdpScannerTest`)
- Ping-Zusammenfassung und Ping-Ausgaben-Parsing (`PingRunnerTest`)
- Wake-on-LAN-Magic-Packet (`WolSenderTest`)
- Traceroute-Formatierung und weitere Ping-Varianten (`TracerouteFormatterTest`,
  `TracerouteParserTest`)
- OUI-Herstellerdatenbank (`VendorDatabaseTest`)

Aktuell: 49 Tests.

## Grenzen und Hinweise

- **Traceroute** nutzt `ping -c 1 -W 1 -t <ttl>`; manche Netze blockieren
  ICMP, dann erscheinen Timeouts. Root wird nicht benötigt.
- **Host-Erkennung** ist heuristisch: Firewalls können Geräte verstecken,
  ARP-Einträge können kurzzeitig veraltet sein.
- **UDP-**Scans sind ohne Root nur „best effort“: Timeouts bedeuten offen
  oder gefiltert, ICMP-Fehler werden nicht auf allen Geräten gemeldet.
- **mDNS** hängt vom Android-NSD-Dienst und Multicast im WLAN ab; in manchen
  Netzen oder auf manchen Geräten werden Dienste gefiltert.
- **OUI-Daten** decken MA-L (24-Bit-Präfixe) ab; sehr neue oder
  lokalisierte MAC-Adressen können unbekannt sein.
- **MAC/Hersteller:** Android 10+ sperrt die ARP-/Nachbartabelle
  (`/proc/net/arp`, Netlink/`ip neigh`) für normale Apps. Der OUI-Lookup
  greift daher nur, wenn eine MAC bekannt ist (z. B. ältere Android-Versionen
  oder Root). Als Ersatz ordnet NetMap Geräte heuristisch über Hostname,
  offene Ports und HTTP/SSH/TLS-Banner ein („Vermutlich: …“).
- **Android 17 / lokales Netzwerk:** Ohne die Berechtigung „Geräte in der
  Nähe“ (`ACCESS_LOCAL_NETWORK`) blockiert Android lokale Verbindungen; die
  App zeigt dann eine Berechtigungskarte auf dem Scan-Bildschirm.

## RethinkDNS / VPN

NetMap hat keinen eigenen VPN-Sondermodus und nutzt die normalen Sockets des
Systems. Wenn RethinkDNS (oder ein anderer lokaler VPN) aktiv ist:

- **Variante A – NetMap komplett am VPN vorbeiführen:** In RethinkDNS die App
  NetMap öffnen und die Regel **„Ausschließen“ (Exclude)** wählen. „App alle
  Proxys umgehen lassen“ (Bypass Universal) reicht **nicht** – das umgeht nur
  universelle Firewall-Regeln, nicht den VPN-Tunnel. In den Android-VPN-
  Einstellungen „Verbindungen ohne VPN blockieren“ ausschalten
  („Durchgehend aktives VPN“ kann anbleiben). Danach sieht NetMap `wlan0` als
  aktives Netz; LAN-Scan und externer Traceroute laufen direkt. RethinkDNS'
  interner WireGuard wird von NetMap dann nicht genutzt.
- **Variante B – VPN/WireGuard fürs Internet behalten:** RethinkDNS →
  **Configure → Network → „Do not route Private IPs“ / „Exclude Private IPs“**
  aktivieren. Dann bleibt der öffentliche Verkehr (inkl. WireGuard) durch
  RethinkDNS geroutet, während `192.168.x.x` direkt über WLAN/Ethernet geht.
  LAN-Scans funktionieren damit; externer ICMP-Traceroute kann durch den
  RethinkDNS-Stack eingeschränkt bleiben.
- Der Screen **Tools → Netzwerk-Interfaces** zeigt, ob NetMap gerade `wlan0`
  oder `tun0` als aktives Netz sieht.

## Roadmap

Geplante Arbeitspakete für die Weiterentwicklung stehen in
[`ROADMAP.md`](ROADMAP.md).

## Datenquellen und Danksagung

- Herstellerdaten: IEEE OUI Registry (MA-L), <https://standards-oui.ieee.org/>
- Idee / Funktionsvorbild: Ning von csicar,
  <https://github.com/csicar/Ning> (LGPL-3.0). NetMap ist eine eigenständige
  Neuimplementierung ohne übernommenen Code.
- Weitere Hinweise zu Lizenzen: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)

## Lizenz

Apache License 2.0 – siehe [`LICENSE`](LICENSE).
