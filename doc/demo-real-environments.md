# Private DEMO und REAL mit gemeinsamer Konfiguration

Beide Instanzen verwenden denselben Java-Code und dasselbe JAR. Nur Datenbank,
Modus und Port unterscheiden sich. Die API-URLs und Rotationsregeln bleiben gleich.

## Zugriffsregeln

- **DEMO:** Nur die einmalig konfigurierte Auth0-User-ID `ROOMIES_DEMO_SUB` darf zugreifen.
  Andere gültig authentifizierte Benutzer erhalten HTTP 403.
- **REAL:** Alle Benutzer mit gültigem Auth0-Access-Token und einer nichtleeren `sub`
  dürfen zugreifen. Neue Benutzer benötigen keine manuelle Freigabe.
- Fehlende, abgelaufene oder ungültige Tokens ergeben in beiden Instanzen HTTP 401.

Die zentrale SecurityFilterChain verwendet ausschliesslich die verifizierte JWT-Identität.
Issuer, Audience, Signatur, RS256 und Zeitclaims werden weiterhin durch den Standarddecoder
geprüft. Header, URL-Parameter, E-Mail oder MongoDB-Member-ID ersetzen keinen Identitätsnachweis.
Auch der Demo-Eigentümer darf REAL verwenden; nur DEMO ist auf eine Person eingeschränkt.

Die bisherige `ROOMIES_ALLOWED_SUBS`-Liste wird nicht mehr verwendet und kann aus alten
lokalen Konfigurationen entfernt werden. Es gibt keine Registrierungsliste für REAL.

## Drei lokale Dateien

Die vorhandene `.env` enthält die gemeinsamen Werte. Verbindungsdaten werden nicht
dupliziert. Die Datei wurde bei dieser Anpassung nicht überschrieben. Ergänze dort
**einmalig deine Auth0-User-ID**:

```dotenv
MONGODB_URI=replace-with-your-existing-mongodb-uri
AUTH0_DOMAIN=your-tenant.eu.auth0.com
AUTH0_AUDIENCE=https://api.roomies.example
ROOMIES_DEMO_SUB=auth0|replace-with-your-user-id
```

`ROOMIES_DEMO_SUB` ist die vollständige **User ID** aus Auth0 → User Management → Users.
Nicht den Access-Token, die E-Mail, die API-Audience oder eine Member-ID eintragen.
DEMO startet ohne eine gültig konfigurierte einzelne ID nicht. Kommas, Wildcards und
Leerzeichen innerhalb der ID werden abgelehnt. REAL benötigt diesen Wert nicht.

Die beiden zusätzlichen lokalen Dateien wurden angelegt und enthalten jeweils nur:

`.env.demo`:

```dotenv
ROOMIES_MODE=DEMO
ROOMIES_DB_NAME=Roomies
SERVER_PORT=8080
```

`.env.real`:

```dotenv
ROOMIES_MODE=REAL
ROOMIES_DB_NAME=RoomiesReal
SERVER_PORT=8081
```

Alle drei lokalen Dateien bleiben durch `.gitignore` ausgeschlossen. Die versionierten
`.env.example`, `.env.demo.example` und `.env.real.example` zeigen dieselbe Aufteilung.
Alte Modus-/Port-/Datenbankeinträge in `.env` möglichst entfernen; die jeweilige
Instanzdatei wird in den neuen VS-Code-Konfigurationen zuletzt geladen.

## Start in VS Code

Die zwei Startkonfigurationen **Roomies DEMO (8080)** und **Roomies REAL (8081)**
wurden in der lokalen `.vscode/launch.json` ergänzt; bestehende andere Konfigurationen
bleiben erhalten. Wähle eine davon im Bereich Run and Debug. Für Parallelbetrieb
anschliessend auch die andere starten.

Jede Konfiguration verwendet ein `envFile`-Array: zuerst `.env`, danach `.env.demo`
beziehungsweise `.env.real`. Die installierte Java-Debug-Erweiterung unterstützt
mehrere Dateien und stellt die Werte als Prozessumgebung bereit. Java lädt die
Dateien weiterhin nicht selbstständig. Für andere Checkouts steht die Vorlage
[vscode-launch-environments.example.json](vscode-launch-environments.example.json) bereit.
Die gemeinsame `.env` muss in beiden Konfigurationen dieselbe Auth0-/MongoDB-Verbindung liefern.

## Dasselbe JAR in zwei PowerShell-Terminals starten

Einmal bauen:

```powershell
.\mvnw.cmd '-Dmaven.compiler.proc=full' package
```

Falls der vorhandene Windows-Wrapper scheitert, dieselben Argumente mit einem installierten
oder gecachten `mvn.cmd` verwenden. Es wurden keine Dependencies ergänzt.

Aus dem Repository-Verzeichnis in Terminal 1:

```powershell
java -jar .\target\roomies-0.0.1-SNAPSHOT.jar '--spring.config.import=file:./.env[.properties],file:./.env.demo[.properties]'
```

In Terminal 2:

```powershell
java -jar .\target\roomies-0.0.1-SNAPSHOT.jar '--spring.config.import=file:./.env[.properties],file:./.env.real[.properties]'
```

Hier lädt Spring Boot beide Dateien durch den **expliziten Import**. Die Endungshinweise
`[.properties]` kennzeichnen das Format. Für diese Variante müssen die Werte als
Java-Properties ohne umschliessende Anführungszeichen und ohne `export` geschrieben
sein, wie in den Beispielen. Die VS-Code-Variante verwendet dagegen den dotenv-Lader
der Erweiterung. Bereits gesetzte Prozessvariablen haben bei Spring Vorrang vor Dateien;
keine widersprüchlichen ROOMIES-/SERVER_PORT-Werte im Terminal behalten.

## Datenbank- und Scheduler-Trennung

`spring.mongodb.database` bezieht seinen Wert aus `ROOMIES_DB_NAME`. Nur die Zuordnungen
DEMO → `Roomies` und REAL → `RoomiesReal` sind erlaubt. Fehlende Modi, falsche Namen
oder widersprüchliche direkte Spring-Datenbank-Overrides verhindern den Start.
Es gibt keinen Fallback auf die andere Datenbank.

Alle Repositories und der MongoTemplate einer Instanz verwenden diese eine Datenbank.
Der ChoreRotation-Scheduler bleibt unverändert und verarbeitet entsprechend nur die
Daten seiner Instanz. REAL erhält keine automatisch erzeugten Beispieldaten. Bestehende
Daten werden nicht migriert oder verändert. MongoDB kann `RoomiesReal` beim ersten
bewussten Schreibzugriff anlegen; die Verbindung benötigt passende Datenbankrechte.
Die Konfiguration erzwingt die Trennung auch dann, wenn die URI einen anderen Datenbankpfad nennt.

## Manuell prüfen

1. Ohne Token `/api/households` an Port 8080 und 8081 aufrufen: jeweils 401.
2. Mit deinem echten API-Access-Token auf beiden Ports zugreifen: erfolgreicher Zugriff,
   sofern dessen `sub` mit `ROOMIES_DEMO_SUB` übereinstimmt und MongoDB erreichbar ist.
3. Mit einem anderen gültig angemeldeten Benutzer: DEMO 403, REAL erfolgreicher Zugriff.
4. Eine leere REAL-Datenbank liefert `[]`; ein bewusster Schreibtest über Port 8081
   darf nur in `RoomiesReal` erscheinen. Solche Atlas-Schreibtests wurden nicht ausgeführt.
5. Falsche Modus-/Datenbankpaare oder fehlende Demo-Identität müssen den Start abbrechen.

## Tests und Grenzen

Die automatisierten Tests prüfen private DEMO, REAL ohne manuelle Freigabeliste,
fehlende/ungültige Tokens, manipulierte Identitäten, Datenbankzuordnung und das explizite
Zusammenführen einer gemeinsamen Datei mit einer Instanzdatei. Die Importtests verwenden
nur temporäre Beispieldateien; echte Secrets werden nicht gelesen. MongoDB-Zugriffe sind
gemockt, JWT-Signaturen werden mit lokalen Testschlüsseln geprüft. Die bestehenden
Controller- und Rotationstests bleiben erhalten.

Diese Freigabe für REAL ersetzt noch keine Member-Zuordnung, Household-Isolation oder
Rollen-/Eigentümerprüfung. Bis zu diesen Folgeissues können gültig authentifizierte
Benutzer die bestehenden REAL-API-Funktionen erreichen. Frontend-Auswahl, Join-Codes und
Onboarding gehören nicht zu dieser Anpassung. Reale Auth0-/Atlas-End-to-End-Tests oder
GUI-Starts beider Instanzen wurden nicht ausgeführt.

Referenzen: [VS-Code-Java: mehrere envFile-Dateien](https://github.com/microsoft/vscode-java-debug/blob/main/Configuration.md),
[Spring Boot: explizite Konfigurationsimporte](https://docs.spring.io/spring-boot/reference/features/external-config.html).
