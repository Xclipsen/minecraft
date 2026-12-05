# Projektanweisungen: la-challenge-network

## Zielbild

- Dieses Repo ist der Grundstein fuer ein lokales Minecraft-Spielmodi-Netzwerk.
- Architektur: Velocity Proxy -> Paper Lobby -> dynamisch gestartete Paper-Instanzen.
- Challenge-Plugins bleiben gameplay-only. Prozessverwaltung, Templates, Ports und Instanzen gehoeren in den Lobby/Controller-Layer.

## Module

- `challenge-plugin`: Paper-Plugin mit Timer, Challenge-Manager, GUI und ersten Beispiel-Challenges.
- `lobby-plugin`: Paper-Lobby-Plugin mit `/challengehub`/`/chub`, lokaler Serververwaltung, GUI und Proxy-Bridge.
- `pvp-plugin`: Paper-Plugin fuer symmetrische Kit-Duelle, per-Kit-Queues, direkte Duelle, generierte Arenen, Citizens-Trainingsbots und YAML-Stats.
- `velocity-plugin`: Velocity-Plugin, das Lobby-Nachrichten annimmt, Backend-Server zur Laufzeit registriert und Spieler transferiert.

## Lobby UX

- Spieler bekommen in der Lobby im ersten Hotbar-Slot einen Nether-Star `Challenge Hub`.
- Rechts- oder Linksklick mit dem Nether-Star oeffnet das Hub-Menue.
- Der Server-Creator ist GUI-basiert: Modus und Name auswaehlen, Einstellungen setzen, dann erstellen oder direkt erstellen/starten/verbinden.
- `la-challenge` ist das feste Core-Plugin normaler Challenge-Instanzen und des persistenten Normal-Survival-Servers.
- Der Creator bietet Challenge-Presets an; auf dem Challenge-Server koennen registrierte Challenges zusaetzlich im `LaChallenge`-GUI verwaltet werden, sofern die Instanzeinstellungen dies erlauben.
- Der Ersteller einer Challenge-Instanz wird in dieser Instanz automatisch OP Level 4, damit Challenge-GUI und Admin-Commands funktionieren.
- Die Chat-Namenseingabe im Creator wird abgefangen und nicht an andere Spieler gesendet.
- Die Lobby-Welt nutzt den `LaChallengeHub`-Void-Generator. Beim Start wird eine kleine Glasplattform bei `0,64,0` angelegt; Spieler werden bei jedem Join dorthin teleportiert.
- In der lokalen Lobby ist FAWE/FastAsyncWorldEdit installiert, damit die Void-Lobby direkt bebaut werden kann.
- `PvP Practice` ist eine geschuetzte, feste Instanz im Hub und kann dort gestartet, gestoppt und betreten, aber nicht geloescht werden.
- PvP-Instanzen bekommen keine automatischen Operatoren; `ops.json` bleibt leer und normale Nutzung laeuft ueber `lapvp.user`.

## PvP

- Alle Duelle sind Mirror-Matches: Beide Teilnehmer erhalten dasselbe ausgewaehlte Kit.
- Die sieben festen Kit-IDs sind `axe_shield`, `sword_pot`, `uhc`, `mace`, `bow_crossbow`, `crystal` und `smp_op`.
- `sword_pot` ist Netherite Pot. `bow_crossbow` ist bewusst eine servereigene Ranged-Practice-Kategorie.
- `KitManager` ist die technische Quelle fuer Loadouts, Slots, Enchantments und Arena-Typen. `KIT-STRATEGIES.md` beschreibt strategische Identitaet, Exploit-Policy und Trainingsziele.
- Attribut-/Breach-Swaps und Pearl-Flash bleiben nur als fortgeschrittenes, versionsabhaengiges Vanilla/Paper-Verhalten erlaubt. Behobene Vanilla-Bugs werden nicht kuenstlich nachgebaut.
- Arena-Typen sind `GENERAL`, `UHC`, `RANGED`, `MACE` und `CRYSTAL`. UHC, Ranged, Mace und Crystal haben eigene Geometrie.
- Weltveraenderungen sind pro Kit allowlist-basiert. Nur aktive Matches duerfen Aktionen ausfuehren; Abbau ist nur fuer getrackte, match-eigene und fuer das Kit freigegebene Bloecke erlaubt.
- UHC deaktiviert natuerliche Regeneration. Crystal-Schaden und Crystal-/Anchor-Nutzung sind auf aktive Crystal-Matches in Crystal-Arenen begrenzt.
- Matchende und Arena-Cleanup entfernen Inventar-/Cursor-Inhalte, gedroppte Items, Projektile, End Crystals sowie getrackte Bloecke und Entities. Countdown-Abbrueche erzeugen keine kompetitiven Stats.
- Mensch-gegen-Mensch-Ergebnisse werden global und additiv pro Kit unter `competitive.kits` in `stats.yml` gespeichert. Bot-Ergebnisse bleiben getrennte Training-Stats.
- Trainingsbots verbrauchen die echten Kit-Ressourcen und bilden Potion-, Shield-, Totem-, Projectile-, Crystal-, Anchor- und Wind-Charge-Aktionen annaehernd ab. Sie sind Trainingsgegner, keine Autoritaet fuer exakte Vanilla-Mechanik.
- Citizens ist fuer Trainingsbots erforderlich und muss als `pvp-jars/citizens.jar` separat bereitgestellt werden; `installLocalNetworkPlugins` laedt Citizens nicht herunter.

## Toolchain

- Java ist per `mise` gepinnt: `java@25.0.2`.
- Paper-Zielversion: `26.3`.
- Velocity-API: `4.2.0`.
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
- Deployments aktualisieren Plugin-JARs anhand des persistierten Instanztyps. Challenge-, Hardcore- und PvP-Core-JARs duerfen niemals gegenseitig in Instanzen kopiert werden.
- Production-Backend-Server sollen weiterhin nur intern gebunden werden; oeffentlich erreichbar ist nur der Velocity-Proxy, wenn die Production-Konfiguration bewusst so gesetzt wurde.
- EULA automatisch akzeptieren.
- Production-Welten und Plugin-Spielstaende unter `/root/workspace/network/instances` benoetigen eine separate, verifizierte Sicherung auf dem Production-Host; das lokale `lab`-Restic-Backup deckt `ionos` nicht ab.

## Entwicklungsregeln

- Keine Challenge-Logik in `lobby-plugin` oder `velocity-plugin` einbauen.
- Neue Challenge-Mechaniken als eigene Klasse unter `challenge-plugin/.../challenge/impl/` anlegen und im Plugin registrieren.
- Jede Challenge muss hinter Timer, Enabled-State und Exclusion-Gate laufen.
- GUI-Inventare ueber eigene `InventoryHolder` erkennen, nicht ueber Titelstrings.
- Dateisystemoperationen fuer Instanzen muessen unter `.local-challenge-network/instances` bleiben.
- Keine Shell-Kommandos aus Spielerinput bauen. Lokale Starts nur ueber allowlistete Pfade und `ProcessBuilder`.
- Neue PvP-Kits oder Loadout-Aenderungen gehoeren in `pvp-plugin/.../kit/KitManager.java`; zugehoerige Weltregeln gehoeren in `KitRules`, nicht in Bot- oder GUI-Code.
- Neue PvP-Matchregeln muessen ueber den zentralen Match-/Protection-Layer laufen und fuer Countdown, Matchstatus, Arena-Grenzen und Kitregeln getestet werden.
- Botentscheidungen duerfen keine Ressourcen erzeugen oder kuenstlichen Bonus-Schaden/Knockback vergeben. Versionsabhaengige Combat-Mechaniken muessen auf dem exakten Paper-Runtime-Stand getestet werden.
- Spielmodusprofile werden beim Erstellen in `instance.properties` persistiert. Start und Deployment muessen anhand dieses Typs exakt das passende Core-Plugin aktualisieren.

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
