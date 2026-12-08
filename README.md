# Roomies

![Tests](.github/badges/tests.svg)
![Coverage](.github/badges/jacoco.svg)
![Branches](.github/badges/branches.svg)

# Inhaltsverzeichnis

- [Einleitung](#einleitung)
- [Boards](#boards)
  - [Explore-Board](#explore-board)
  - [Create-Board](#create-board)
  - [Evaluate-Board](#evaluate-board)
  - [Diskussion Feedback Pitch](#diskussion-feedback-pitch)
- [Anforderungen](#anforderungen)
  - [Use-Case Diagramm](#use-case-diagramm)
  - [Fachliches Datenmodell](#fachliches-datenmodell)
  - [UI-Mockup](#ui-mockup)
- [Implementation](#implementation)
  - [Tests und Code Coverage](#tests-und-code-coverage)
  - [Backend mit Docker](#backend-mit-docker)
  - [Frontend](#frontend)
  - [KI-Funktionen](#ki-funktionen)
  - [Optionale Anforderungen](#optionale-anforderungen)
- [Fazit](#fazit)
  - [Stand der Implementation](#stand-der-implementation)

# Einleitung

Roomies ist eine Web-Applikation zur zentralen Organisation von Wohngemeinschaften. Haushaltsaufgaben, gemeinsame Ausgaben, Einkaufslisten und Beiträge der einzelnen Mitglieder werden in einer Anwendung gebündelt. Ein Gamification-System mit Chore Points, Reliability Points, Community Points, Rankings, Achievements und Streaks soll die Organisation transparenter und motivierender gestalten.


Roomies unterstützt Personen, die gemeinsam in einer Wohngemeinschaft leben, bei der Organisation ihres Alltags. Typische Aufgaben wie Putzen, gemeinsame Einkäufe oder das Aufteilen von Ausgaben werden häufig über verschiedene Apps, Chats oder manuelle Listen koordiniert.

Die Anwendung führt diese Bereiche in einer zentralen Plattform zusammen. Zusätzlich werden Beiträge der WG-Mitglieder über ein transparentes Gamification-System sichtbar gemacht. Dabei werden nicht die finanziellen Möglichkeiten einer Person bewertet, sondern Haushaltsarbeit, Zuverlässigkeit und freiwillige Beiträge zur Gemeinschaft.

Ziel ist eine übersichtliche und einfach bedienbare Anwendung, die den administrativen Aufwand innerhalb einer WG reduziert und eine nachvollziehbare Aufgaben- und Kostenverteilung unterstützt. 

# Boards

## Explore-Board

### TRENDS & TECHNOLOGIE

- Zunehmende Digitalisierung alltäglicher Organisationsaufgaben
- Gemeinsames und geteiltes Wohnen
- Mobile und webbasierte Anwendungen
- Cloudbasierte Datenspeicherung
- Gamification zur Förderung von Motivation und Beteiligung
- KI-gestützte Assistenzfunktionen
- Automatisierung wiederkehrender Aufgaben
- Personalisierte Dashboards und Statistiken
- Authentifizierung über externe Identity Provider
- Integration verschiedener organisatorischer Funktionen in einer Plattform

### POTENTIELLE PARTNER & WETTBEWERB

**Potenzielle Partner**

- **Auth0:** Authentifizierung und Verwaltung der Benutzeridentitäten
- **Microsoft Azure:** Hosting von Frontend und Backend
- **MongoDB Atlas:** Cloudbasierte Persistenz der Anwendungsdaten
- **GitHub:** Versionsverwaltung, Projektmanagement und CI/CD
- **KI-Anbieter über Spring AI:** Bereitstellung einer KI-Funktion innerhalb der Anwendung
- **Studentenwohnheime oder Wohnorganisationen:** mögliche Multiplikatoren oder spätere institutionelle Nutzer

**Wettbewerb und Substitute**

- **Splitwise:** Aufteilung gemeinsamer Ausgaben
- **To-do- und Task-Management-Anwendungen:** Verwaltung von Haushaltsaufgaben
- **Notiz- und Einkaufslisten-Apps:** Verwaltung gemeinsamer Einkäufe
- **Messenger wie WhatsApp:** informelle Organisation und Kommunikation innerhalb einer WG
- **Allgemeine Organisationstools wie Trello oder Notion:** flexible Verwaltung gemeinsamer Aufgaben

### FAKTEN

- Roomies wird als Web-Applikation umgesetzt
- Es bestehen zwei Benutzerrollen: WG Admin und WG Mitglied
- Ein WG Admin erstellt eine WG
- Mitglieder treten über einen Einladungscode einer WG bei
- Eine WG besitzt eine gemeinsame Einkaufsliste
- Haushaltsaufgaben werden Mitgliedern zugeteilt
- Haushaltsaufgaben besitzen einen Punktewert und eine Deadline
- Gemeinsame Ausgaben können auf mehrere Mitglieder aufgeteilt werden
- Ausgabenanteile besitzen einen Zahlungsstatus und eine Deadline
- Chore Points bewerten die erledigte Haushaltsarbeit
- Reliability Points bewerten die Einhaltung von Deadlines
- Community Points sollen freiwillige Beiträge zur Gemeinschaft berücksichtigen
- Die Teilbereiche sollen später zu einem Roomie Score zusammengeführt werden
- Rankings, Achievements und Streaks ergänzen die Gamification

### USER

Primäre Nutzer sind Personen, die gemeinsam in einer Wohngemeinschaft leben.

Typische Merkmale:

- mehrere Personen teilen einen Haushalt
- gemeinsame Haushaltsaufgaben
- gemeinsame oder teilweise gemeinsame Ausgaben
- gemeinsamer Einkaufsbedarf
- unterschiedliche Tagesabläufe und Verfügbarkeiten
- Bedarf nach klaren Zuständigkeiten
- Wunsch nach möglichst geringem Organisationsaufwand
- Nutzung digitaler Anwendungen zur Alltagsorganisation

Unterschieden werden zwei Rollen:

- **WG Mitglied:** nutzt die alltäglichen Funktionen von Roomies
- **WG Admin:** besitzt alle Funktionen eines WG Mitglieds und zusätzliche Verwaltungsrechte

### POTENZIALFELDER

- Haushaltsaufgaben
- Aufgabenverteilung
- gemeinsame Ausgaben
- offene Zahlungen
- Einkaufsorganisation
- Pünktlichkeit und Zuverlässigkeit
- Transparenz der Beiträge
- Motivation
- Gamification
- gemeinschaftliche Aktivitäten
- Automatisierung wiederkehrender Abläufe

### ERKENNTNISSE

Die folgenden Punkte stellen derzeit Arbeitshypothesen dar und müssen im weiteren Projektverlauf durch Nutzerfeedback überprüft werden:

- WG-Organisation erfolgt häufig über mehrere voneinander getrennte Werkzeuge
- Fehlende Zuständigkeiten können zu zusätzlicher Abstimmung führen
- Gemeinsame Ausgaben benötigen eine transparente Aufteilung
- Geld allein bildet den Beitrag einer Person zum gemeinsamen Haushalt nicht vollständig ab
- Haushaltsarbeit und Zuverlässigkeit sind ebenfalls relevante Beiträge
- Eine rein kompetitive Gamification kann kontraproduktiv sein
- Rankings sollten deshalb durch gemeinsame Ziele, Achievements und Streaks ergänzt werden
- Gamification muss nachvollziehbar sein, damit Punkte nicht willkürlich wirken
- Ein Gesamtscore sollte aus transparenten Teilbereichen bestehen

### BEDÜRFNISSE

- Gemeinsame Aufgaben übersichtlich organisieren
- Zuständigkeiten nachvollziehbar festlegen
- Gemeinsame Ausgaben transparent aufteilen
- Offene Zahlungen einfach erkennen
- Gemeinsame Einkäufe zentral erfassen
- Beiträge einzelner Mitglieder sichtbar machen
- Zuverlässigkeit bei Aufgaben und Zahlungen fördern
- Verwaltungsaufwand innerhalb der WG reduzieren
- Eine zentrale Übersicht über relevante WG-Themen erhalten

### TOUCHPOINTS

- Registrierung und Login
- WG erstellen
- Einladungscode erhalten
- WG beitreten
- Dashboard
- Haushaltsaufgaben
- Einkaufsliste
- Finanzübersicht
- offene Zahlungen
- Roomie Score
- Rankings
- Achievements
- Streaks
- später möglicherweise Benachrichtigungen

### WIE KÖNNEN WIR?

**Wie können wir WG-Mitgliedern helfen, Haushaltsaufgaben, gemeinsame Ausgaben und Einkäufe zentral zu organisieren und ihre Beiträge transparent und motivierend darzustellen, ohne zusätzlichen Verwaltungsaufwand zu erzeugen?**

## Create-Board

### IDEEN-BESCHREIBUNG

Roomies ist eine zentrale Organisationsplattform für Wohngemeinschaften, die Haushaltsaufgaben, gemeinsame Ausgaben und Einkaufslisten miteinander verbindet. Ein Gamification-System macht Beiträge und Zuverlässigkeit transparent und soll die aktive Beteiligung der Mitglieder fördern.

### ADRESSIERTE NUTZER

- Personen in Wohngemeinschaften
- WG-Mitglieder mit gemeinsamen Haushaltsaufgaben und Ausgaben
- WG-Admins mit zusätzlicher organisatorischer Verantwortung
- Besonders geeignet für kleinere und mittlere Wohngemeinschaften

### ADRESSIERTE BEDÜRFNISSE

- einfache Organisation gemeinsamer Aufgaben
- transparente Kostenverteilung
- zentrale Einkaufsliste
- klare Verantwortlichkeiten
- nachvollziehbare Beiträge der einzelnen Mitglieder
- Motivation zur regelmässigen Beteiligung
- weniger Abstimmungsaufwand

### PROBLEME

- Informationen und Aufgaben sind auf verschiedene Tools verteilt
- Zuständigkeiten und offene Verpflichtungen sind teilweise unübersichtlich
- Beiträge zur WG werden häufig nur finanziell und nicht gesamtheitlich betrachtet

### IDEENPOTENZIAL

**Mehrwert: 7/10**

🔵🔵🔵🔵🔵🔵🔵⚪️⚪️⚪️

Roomies löst mehrere wiederkehrende organisatorische Probleme innerhalb einer WG. Die Probleme sind im Normalfall nicht existenziell, treten jedoch regelmässig auf und können zu zusätzlichem Abstimmungsaufwand oder Konflikten führen.

**Übertragbarkeit: 6/10**

🔵🔵🔵🔵🔵🔵⚪️⚪️⚪️⚪️

Die Grundidee ist auf viele Wohngemeinschaften übertragbar. Einzelne Funktionen könnten später auch für andere gemeinsam organisierte Haushalte oder Wohnformen verwendet werden.

**Machbarkeit: 4/10**

🔵🔵🔵🔵⚪️⚪️⚪️⚪️⚪️⚪️

Die Kernfunktionen können mit etablierten Webtechnologien umgesetzt werden. Zusätzliche Komplexität entsteht insbesondere durch Authentifizierung, Rollenverwaltung, Gamification, automatisierte Tests, Deployment und KI-Integration.

### DAS WOW

**Der Roomie Score verbindet Haushaltsarbeit, Zuverlässigkeit und freiwillige Beiträge in einem transparenten Gamification-System.**

Im Unterschied zu einer reinen Ausgaben-App wird damit nicht nur betrachtet, wer Geld ausgegeben hat. Beiträge zum gemeinsamen Haushalt werden über mehrere Dimensionen sichtbar gemacht.

### HIGH-LEVEL-KONZEPT

**Ein digitales Betriebssystem für die WG.**

Roomies kombiniert die Funktionen einer Ausgabenverwaltung, eines Haushaltsplans und einer gemeinsamen Einkaufsliste mit einem Gamification-System.

### WERTVERSPRECHEN

**Roomies bündelt die wichtigsten organisatorischen Aufgaben einer WG in einer Anwendung und schafft Transparenz über Aufgaben, Ausgaben und Beiträge der einzelnen Mitglieder. Gamification unterstützt eine aktive und zuverlässige Beteiligung, ohne finanzielle Leistungsfähigkeit als Massstab zu verwenden.**

## Evaluate-Board

### KANÄLE

- Empfehlungen innerhalb bestehender WGs
- Einladung über WG-Code
- Hochschulen und Studentenorganisationen
- Studentenwohnheime
- Social Media
- Online-Communities für Studierende und Wohngemeinschaften
- QR-Codes oder Flyer in Studentenwohnheimen
- Partnerschaften mit Wohnorganisationen

Der Einladungscode besitzt zusätzlich einen natürlichen viralen Effekt: Ein WG Admin muss weitere Mitglieder der WG aktiv zur Anwendung einladen.

### UNFAIRER VORTEIL

Ein klarer und dauerhaft schwer kopierbarer Vorteil ist zum aktuellen Zeitpunkt noch nicht validiert.

Mögliche Differenzierungsmerkmale sind:

- Kombination aus Haushaltsaufgaben, Ausgaben, Einkauf und Gamification
- transparente Trennung zwischen Chore, Reliability und Community Points
- Roomie Score als zusammengeführte Sicht auf unterschiedliche Beiträge
- gemeinsame sowie individuelle Gamification
- durch Nutzung entstehende WG-Historie mit Aufgaben-, Zahlungs- und Punktedaten
- starke Einbindung einer gesamten WG durch den gemeinsamen Einladungscode

### KPI

- Anzahl aktiver WGs
- Anzahl aktiver Nutzer
- durchschnittliche Anzahl Mitglieder pro WG
- wöchentlich aktive Nutzer
- Anteil rechtzeitig erledigter Haushaltsaufgaben
- Anteil rechtzeitig beglichener Zahlungen
- Anzahl erfasster Chores pro Woche
- Anzahl erfasster Ausgaben
- Nutzung der Einkaufsliste
- Nutzung von Rankings und Achievements
- Anzahl erreichter Streaks
- Wiederkehrrate der Nutzer
- Anteil aktiver Mitglieder innerhalb einer WG

### EINNAHMEQUELLEN

Für Roomies wäre langfristig ein **Freemium-Modell** denkbar.

**Kostenlose Basisversion**

- WG-Verwaltung
- Haushaltsaufgaben
- Einkaufsliste
- grundlegende Finanzverwaltung
- grundlegende Gamification

**Mögliche Premium-Funktionen**

- erweiterte Statistiken
- zusätzliche KI-Funktionen
- individuelle Challenges
- erweiterte Automatisierung
- zusätzliche Auswertungen
- umfangreichere Personalisierung

Eine alternative Einnahmequelle wäre eine Lizenzierung an Studentenwohnheime oder professionelle Wohnanbieter.

Für die Projektarbeit steht jedoch die technische Umsetzung des Prototyps im Vordergrund. Ein Geschäftsmodell wird nicht produktiv umgesetzt.

## Diskussion Feedback Pitch

Der Pitch wurde zum aktuellen Zeitpunkt noch nicht durchgeführt.

Dieser Abschnitt wird nach dem Pitch mit dem erhaltenen Feedback sowie einer kurzen Diskussion und Stellungnahme ergänzt.

# Anforderungen

## Use-Case Diagramm

![Use-Case-Diagramm von Roomies](doc/uc-diagram.drawio.svg)

Das Use-Case-Diagramm zeigt die wichtigsten Funktionen aus Sicht der beiden Benutzerrollen.

**Akteure**

- WG Mitglied
- WG Admin
- Auth0

Der WG Admin ist eine Spezialisierung des WG Mitglieds und besitzt alle Funktionen eines normalen Mitglieds sowie zusätzliche Verwaltungsrechte.

**Zentrale Use Cases des WG Mitglieds**

- anmelden und authentifizieren
- einer WG beitreten
- Profil verwalten
- Haushaltsaufgaben verwalten
- Einkaufsliste verwalten
- Ausgaben erfassen
- Zahlungen begleichen
- Roomie Score und Achievements ansehen

**Zusätzliche Use Cases des WG Admins**

- WG erstellen
- Mitglieder verwalten

## Fachliches Datenmodell

![ER-Diagramm von Roomies](doc/er-modell.drawio.svg)

Das fachliche Datenmodell bildet aktuell folgende Entitäten ab:

### Haushalt

Repräsentiert eine WG.

Wichtige Attribute:

- Name
- Adresse
- Wohnfläche
- Einladungscode

Ein Haushalt besitzt mehrere Mitglieder, Aufgaben, Ausgaben und Einkaufsartikel.

### Mitglied

Repräsentiert die anwendungsspezifischen Informationen eines WG-Mitglieds. Die Authentifizierung selbst wird über Auth0 verwaltet.

Wichtige Attribute:

- Name
- E-Mail
- Rolle

Ein Mitglied gehört zu einem Haushalt und kann Aufgaben, Ausgaben und Ausgabenanteile besitzen.

### Aufgabe

Repräsentiert eine Haushaltsaufgabe.

Wichtige Attribute:

- Titel
- Punkte
- Deadline
- Status

Eine Aufgabe wird einem Mitglied zugewiesen und gehört zu einem Haushalt.

**Zustände**

```text
OPEN
→ ASSIGNED
→ IN_PROGRESS
→ DONE
```

## UI-Mockup

Die folgenden UI-Mockups veranschaulichen das geplante Design und die wichtigsten Funktionen der Web-Applikation Roomies. Die Benutzeroberfläche setzt auf eine übersichtliche Navigation, ein einheitliches Farbschema und eine intuitive Bedienung.

### 1. Dashboard – WG-Übersicht

![Dashboard – WG-Übersicht](doc/mockups/mockup_1.png)

Das Dashboard bildet die zentrale Startseite von Roomies. Es bietet den WG-Mitgliedern einen Überblick über ihre Wohngemeinschaft und die wichtigsten Informationen des Alltags.

Angezeigt werden offene Haushaltsaufgaben, ausstehende Zahlungen, die gemeinsame Einkaufsliste sowie der persönliche Roomie Score. Zusätzlich werden aktuelle Streaks, Rankings und die Mitglieder der WG dargestellt.

Ziel des Dashboards ist es, alle relevanten Informationen übersichtlich zusammenzufassen und einen schnellen Zugriff auf die einzelnen Funktionen zu ermöglichen.

### 2. Haushaltsaufgaben – Chores & Gamification

![Haushaltsaufgaben – Chores & Gamification](doc/mockups/mockup_2.png)

Die Aufgabenübersicht dient der Verwaltung und Organisation der Haushaltsaufgaben innerhalb einer WG.

Aufgaben können erstellt, Mitgliedern zugewiesen und mit einer Deadline sowie einem Punktewert versehen werden. Der aktuelle Bearbeitungsstatus wird angezeigt und kann entsprechend aktualisiert werden. Wiederkehrende Aufgaben sollen durch eine rotierende Zuweisung möglichst ausgewogen auf die Mitglieder verteilt werden.

Erledigte Aufgaben werden durch **Chore Points** belohnt. Ergänzend visualisiert die Benutzeroberfläche das wöchentliche Chore-Ranking, den aktuellen Chore Hero sowie erreichte Streaks und Achievements.

Dadurch sollen die Aufgabenverteilung transparent gestaltet und die Mitglieder zur regelmässigen Beteiligung motiviert werden.

### 3. Finanzverwaltung – Gemeinsame Ausgaben

![Finanzverwaltung – Gemeinsame Ausgaben](doc/mockups/mockup_3.png)

Die Finanzübersicht ermöglicht die zentrale Verwaltung gemeinsamer WG-Ausgaben und finanzieller Verpflichtungen.

Mitglieder können Ausgaben mit Titel, Betrag, beteiligten Personen und Zahlungsfrist erfassen. Die Kosten können gleichmässig oder individuell auf die Mitglieder aufgeteilt werden.

Eine Übersicht zeigt bereits bezahlte und noch offene Beträge, Zahlungsfristen sowie die jeweiligen Ausgabenanteile der WG-Mitglieder. Zusätzlich können monatliche Fixkosten und die gesamte Kostenverteilung eingesehen werden.

Die Pünktlichkeit von Zahlungen wird über **Reliability Points** bewertet und fliesst in den Roomie Score ein. Die Höhe einer Zahlung selbst wird nicht mit Punkten belohnt.

### 4. KI-WG-Erstellung – AI Flat Setup

![KI-WG-Erstellung – AI Flat Setup](doc/mockups/mockup_4.png)

Die KI-gestützte WG-Erstellung soll den Einrichtungsprozess einer neuen Wohngemeinschaft vereinfachen und stellt den geplanten **Wow-Faktor** von Roomies dar.

Der WG Admin beschreibt seine Wohngemeinschaft in einem natürlichsprachlichen Prompt. Dabei können beispielsweise der WG-Name, die Mitgliederanzahl, vorhandene Räume, gemeinsame Fixkosten und gewünschte Haushaltsaufgaben angegeben werden.

Die KI verarbeitet diese Angaben und erstellt einen strukturierten Vorschlag mit WG-Einstellungen, wiederkehrenden Aufgaben, Punktewerten und gemeinsamen Fixkosten.

Der generierte Entwurf kann vor der Übernahme überprüft und angepasst werden. Nach der Bestätigung wird die WG erstellt und ein Einladungscode für die weiteren WG-Mitglieder bereitgestellt.

Ziel dieser Funktion ist es, die Erstellung einer neuen WG mit möglichst geringem manuellem Aufwand zu ermöglichen.

# Implementierung

## Backend-Authentifizierung

Das Spring-Boot-Backend validiert Auth0-Access-Tokens als OAuth2 Resource Server.
Die bestehenden API-Endpunkte benötigen einen gültigen RS256-Bearer-Token mit
passendem Issuer und der Audience `https://api.roomies.example`.
Konfiguration, Postman-Beispiele und Testumfang stehen in
[Backend-Authentifizierung](doc/backend-authentication.md); Platzhalter für die
benötigten Umgebungsvariablen enthält [.env.example](.env.example).

Frontend-Anfragen ohne gültigen Token erhalten HTTP 401. Die Tokenweitergabe
wird im separaten Frontend gepflegt. Die Onboarding-API verknüpft neue
Mitgliedschaften mit der verifizierten Auth0-Identität.

## DEMO und REAL

Dieselbe Anwendung kann als zwei getrennte Prozesse betrieben werden:
`DEMO` mit der bestehenden Datenbank `Roomies` und `REAL` mit `RoomiesReal`.
Die gemeinsamen Auth0-/MongoDB-Werte stehen in `.env`; `.env.demo` und `.env.real`
enthalten nur Modus, Datenbank und Port. Ungültige Datenbankzuordnungen verhindern
den Start. DEMO ist über `ROOMIES_DEMO_SUB` auf die eigene Auth0-Identität beschränkt;
REAL stellt Onboarding und WG-gebundene API-Funktionen bereit. Bei Zugriffen
auf WG-Daten prüft das Backend die Mitgliedschaft und die nötigen Rechte anhand
der verifizierten Auth0-Identität. Die Regeln und Postman-Beispiele stehen unter
[WG-Berechtigungen](doc/household-authorization.md).

Beispielkonfigurationen, Startanleitungen für Windows/VS Code und Testumfang
stehen in [DEMO und REAL getrennt betreiben](doc/demo-real-environments.md).

Unter [WG-Onboarding](doc/household-onboarding.md) stehen die Endpunkte,
Postman-Beispiele und die Voraussetzungen für MongoDB-Transaktionen in REAL.

## Tests und Code Coverage

`mvnw.cmd clean verify` (Windows) oder `./mvnw clean verify` (Linux/macOS)
führt die Backend-Tests aus. JaCoCo erstellt den HTML-, XML- und CSV-Report
unter `target/site/jacoco/`. Von Lombok generierte Methoden werden bei der
Coverage-Berechnung automatisch herausgefiltert.

In GitHub Actions stehen `surefire-reports` und `jacoco-report` unter
**Artifacts** des jeweiligen Laufs bereit. Nach erfolgreicher CI auf `main`
aktualisiert der Bot die Badges bei geänderten Werten. **Tests** zeigt die
Anzahl bestandener Tests, **Coverage** die Zeilenabdeckung und **Branches**
die Abdeckung der Codeverzweigungen. Die Badges zeigen die zuletzt
veröffentlichten erfolgreichen Messwerte. Der aktuelle Build-Status steht im
jeweiligen Actions-Lauf.

### JaCoCo-Report für Moodle

1. Führe Maven wie oben beschrieben mit `clean verify` aus.
2. Öffne `target/site/jacoco/index.html` im Browser und prüfe die Abdeckung.
3. Archiviere den unveränderten Ordner `target/site/jacoco/` als `jacoco.zip`.
   Unter Windows erstellt dieser PowerShell-Befehl das ZIP im Build-Ordner.

   ```powershell
   Compress-Archive -LiteralPath target/site/jacoco -DestinationPath target/jacoco.zip -Force
   ```

4. Lade `jacoco.zip` in Moodle hoch. Das Archiv enthält den Ordner `jacoco`
   mit allen Reportdateien.

## Backend mit Docker

Starte Docker Desktop mit Linux-Containern und öffne PowerShell im Backend-Ordner.
Für den Start brauchst du die [lokale REAL-/DEMO-Konfiguration](doc/demo-real-environments.md)
und eine erreichbare MongoDB-Instanz. Verwende in den `.env`-Dateien das Format
`KEY=value`. Entferne bei einer umschlossenen `MONGODB_URI` die äusseren
Anführungszeichen, da Docker sie beim Einlesen als Teil des Werts behandelt.

```powershell
docker build -t roomies-backend:local .

docker run -d --name roomies-demo -p 127.0.0.1:8080:8080 --env-file .env --env-file .env.demo --env SERVER_PORT=8080 roomies-backend:local
docker run -d --name roomies-real -p 127.0.0.1:8081:8080 --env-file .env --env-file .env.real --env SERVER_PORT=8080 roomies-backend:local
```

Beide Container verwenden dasselbe Image und sind gleichzeitig über
`localhost:8080` (DEMO) und `localhost:8081` (REAL) erreichbar. Im Container
lauscht Spring Boot jeweils auf Port 8080. Falls dort lokal bereits eine
Roomies-Instanz einen Host-Port belegt, stoppe diese vor dem Start.

| Runtime-Variable | DEMO | REAL |
| --- | --- | --- |
| `ROOMIES_MODE` | `DEMO` | `REAL` |
| `ROOMIES_DB_NAME` | `Roomies` | `RoomiesReal` |
| `ROOMIES_DEMO_SUB` | Eigene vollständige Auth0-User-ID | Optional |
| `MONGODB_URI`, `AUTH0_DOMAIN`, `AUTH0_AUDIENCE` | Aus `.env` | Aus `.env` |
| `SERVER_PORT` | `8080` im Container | `8080` im Container |

`ROOMIES_CHORE_ROTATION_SCHEDULING_ENABLED` ist optional und standardmässig
aktiv. Für einen lokalen Start ohne automatische Verarbeitung kannst du
`--env ROOMIES_CHORE_ROTATION_SCHEDULING_ENABLED=false` ergänzen.
Speichergrenzen lassen sich zur Laufzeit mit `--memory` und JVM-Optionen über
`JAVA_TOOL_OPTIONS` setzen. Das Image verwendet `Europe/Zurich` als
Standardzeitzone für die Umrechnung bestehender MongoDB-Datumswerte.

```powershell
docker run --rm --entrypoint java roomies-backend:local -version
docker run --rm --entrypoint sh roomies-backend:local -c 'test -r /app/app.jar && id'
docker logs roomies-demo
docker logs roomies-real
docker port roomies-demo 8080
docker port roomies-real 8080
curl.exe -i http://localhost:8080/api/households
curl.exe -i http://localhost:8081/api/onboarding/memberships
docker stop roomies-demo roomies-real
docker rm roomies-demo roomies-real
```

Beide API-Aufrufe sollen ohne Access-Token HTTP 401 liefern. Eine falsche
Modus-/Datenbankkombination lässt sich mit einem absichtlich ungültigen Start
prüfen. Dieser Befehl benutzt eine lokale Test-URI im Container.

```powershell
docker run --rm --env MONGODB_URI=mongodb://127.0.0.1:1/?serverSelectionTimeoutMS=500 --env AUTH0_DOMAIN=roomies-test.invalid --env AUTH0_AUDIENCE=https://api.roomies.example --env ROOMIES_MODE=DEMO --env ROOMIES_DB_NAME=RoomiesReal roomies-backend:local
```

Der Start muss mit `ROOMIES_DB_NAME does not match ROOMIES_MODE` abbrechen.
Für ein späteres Azure-Deployment müssen Registry, Runtime-Variablen und die
Weiterleitung an Container-Port 8080 eingerichtet werden. Beim Skalieren auf
null Instanzen kann der ChoreRotation-Scheduler keine geplanten Aufgaben
ausführen, solange kein Container läuft.
