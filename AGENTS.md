# Projektanweisungen: la-challenge-network

## Zielbild

- Dieses Repo ist der Grundstein fuer ein lokales Minecraft-Challenge-Netzwerk.
- Architektur: Velocity Proxy -> Paper Lobby -> dynamisch gestartete Paper-Challenge-Instanzen.
- Challenge-Plugins bleiben gameplay-only. Prozessverwaltung, Templates, Ports und Instanzen gehoeren in den Lobby/Controller-Layer.

## Module

- `challenge-plugin`: Paper-Plugin mit Timer, Challenge-Manager, GUI und ersten Beispiel-Challenges.
- `lobby-plugin`: Paper-Lobby-Plugin mit `/challengehub`/`/chub`, lokaler Serververwaltung, GUI und Proxy-Bridge.
- `velocity-plugin`: Velocity-Plugin, das Lobby-Nachrichten annimmt, Backend-Server zur Laufzeit registriert und Spieler transferiert.

## Lobby UX

- Spieler bekommen in der Lobby im ersten Hotbar-Slot einen Nether-Star `Challenge Hub`.
- Rechts- oder Linksklick mit dem Nether-Star oeffnet das Hub-Menue.
- Der Server-Creator ist GUI-basiert: Template anklicken, Plugins togglen, optional Namen per Chat setzen, dann erstellen oder direkt erstellen/starten/verbinden.
- `la-challenge` ist das feste Core-Challenge-Plugin und wird in jede neue Challenge-Instanz kopiert.
- Einzelne Challenges werden nicht im Lobby-Creator gewaehlt, sondern pro Challenge-Server im `LaChallenge`-GUI per `/challenge menu` getoggelt.
- Der Ersteller einer Challenge-Instanz wird in dieser Instanz automatisch OP Level 4, damit Challenge-GUI und Admin-Commands funktionieren.
- Die Chat-Namenseingabe im Creator wird abgefangen und nicht an andere Spieler gesendet.
- Die Lobby-Welt nutzt den `LaChallengeHub`-Void-Generator. Beim Start wird eine kleine Glasplattform bei `0,64,0` angelegt; Spieler werden bei jedem Join dorthin teleportiert.
- In der lokalen Lobby ist FAWE/FastAsyncWorldEdit installiert, damit die Void-Lobby direkt bebaut werden kann.

## Toolchain

- Java ist per `mise` gepinnt: `java@25.0.2`.
- Paper-Zielversion: `26.1.2`.
- Velocity-API: `3.5.0-SNAPSHOT`.
- Gradle Wrapper verwenden, sobald vorhanden: `./gradlew`.
- Wenn die Shell Java 25 nicht aktiv hat: `mise exec java@25.0.2 -- ./gradlew build`.

## Lokales Netzwerk

- Lokales Netzwerk liegt in `.local-challenge-network/`.
- Dieser lokale Bereich ist der Entwicklungs- und Testbereich auf `la@lab` unter `/home/la/Documents/workspace/minecraft`.
- Backend-Server duerfen nur an `127.0.0.1` gebunden werden.
- EULA nicht automatisch akzeptieren. Server starten erst, wenn die jeweiligen `eula.txt` bewusst auf `eula=true` gesetzt wurden.
- JARs ins lokale Netzwerk kopieren:

```bash
./gradlew installLocalNetworkPlugins
```

- Start/Stop des lokalen Netzwerks:

```bash
.local-challenge-network/start-network.sh
.local-challenge-network/stop-network.sh
```

## Production Netzwerk

- Production liegt per SSH auf `ionos` unter `/root/workspace/network`.
- Der Production-Bereich ist ein Runtime-Bereich, kein Git-Arbeitsbaum.
- Updates von lokal nach Production werden mit folgendem Skript verschickt:

```bash
scripts/deploy-production.sh
```

- Das Skript baut lokal, kopiert nur Plugin-JARs und `plugin-catalog.json` nach Production und aktualisiert vorhandene Challenge-Instanz-Pluginordner.
- Worlds, Instanzen, Logs, PID-Dateien, `forwarding.secret`, EULA-Dateien und Server-Konfigurationen duerfen nicht per Update-Skript ueberschrieben werden.
- Production-Backend-Server sollen weiterhin nur intern gebunden werden; oeffentlich erreichbar ist nur der Velocity-Proxy, wenn die Production-Konfiguration bewusst so gesetzt wurde.
- EULA nicht automatisch akzeptieren. Auch auf Production muessen `eula.txt` Dateien bewusst auf `eula=true` gesetzt werden.

## Entwicklungsregeln

- Keine Challenge-Logik in `lobby-plugin` oder `velocity-plugin` einbauen.
- Neue Challenge-Mechaniken als eigene Klasse unter `challenge-plugin/.../challenge/impl/` anlegen und im Plugin registrieren.
- Jede Challenge muss hinter Timer, Enabled-State und Exclusion-Gate laufen.
- GUI-Inventare ueber eigene `InventoryHolder` erkennen, nicht ueber Titelstrings.
- Dateisystemoperationen fuer Instanzen muessen unter `.local-challenge-network/instances` bleiben.
- Keine Shell-Kommandos aus Spielerinput bauen. Lokale Starts nur ueber allowlistete Pfade und `ProcessBuilder`.

## Checks

- Nach Codeaenderungen mindestens:

```bash
./gradlew build
```

- Bei Netzwerk-Aenderungen zusaetzlich:

```bash
./gradlew installLocalNetworkPlugins
```

## Naechste sinnvolle Ausbaustufen

- Sidecar-Controller mit HTTP/Socket-API statt Prozessverwaltung direkt im Lobby-Plugin.
- Persistenter Plugin-Katalog mit Versionen und erlaubten Modifier-Kombinationen.
- Status-Polling per Server-Ping und Crash-Erkennung mit Log-Auszug.
- Ingame Create-Flow mit Template-Auswahl, Plugin-Auswahl, Name und Join-Button.
