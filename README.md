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
  - [REAL-Backend auf Azure bereitstellen](#real-backend-auf-azure-bereitstellen)
  - [DEMO-Backend auf Azure bereitstellen](#demo-backend-auf-azure-bereitstellen)
  - [Frontend](#frontend)
  - [KI-Funktionen](#ki-funktionen)
    - [Spring AI – Aufgabentitel vorschlagen](#spring-ai--aufgabentitel-vorschlagen)
    - [KI-Chat – Aufgaben, Einkauf und Finanzen](#ki-chat--aufgaben-einkauf-und-finanzen)
    - [Mit KI erstellen](#mit-ki-erstellen)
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

Die vollständigen Postman-Collections für beide Backends stehen unter [Roomies API in Postman](doc/postman.md).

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

## KI-Funktionen

### Spring AI – Aufgabentitel vorschlagen

Roomies nutzt Spring AI **2.0.2** mit dem ZHAW-Gateway
`https://llm-gateway.91.98.233.101.sslip.io/v1`. Setze lokal in der ignorierten
`.env` die Variable `OPENAI_API_KEY` auf deinen Kursschlüssel. `OPENAI_MODEL`
ist optional und hat den Standardwert `gpt-6-luna`.

Starte **Roomies REAL (8081)** oder **Roomies DEMO (8080)** in VS Code. Die
Startkonfiguration lädt `.env` und die Datei des gewählten Modus. Aus PowerShell
kannst du dieselben Dateien explizit als Properties importieren.

```powershell
.\mvnw.cmd -DskipTests package
java -jar .\target\roomies-0.0.1-SNAPSHOT.jar '--spring.config.import=file:./.env[.properties],file:./.env.real[.properties]'
```

Für DEMO ersetze `.env.real` durch `.env.demo`. Führe den Request in einem
zweiten Terminal aus oder importiere die
[Postman-Sammlung](doc/ai-chore-suggestions.postman_collection.json).
Verwende einen Auth0-Access-Token und eine Haushalts-ID aus dem gewählten Modus.
Teste mit ein bis zwei kurzen Beispielen, um das Kurskontingent zu schonen.

```powershell
$accessToken = [System.Net.NetworkCredential]::new('', (Read-Host 'Auth0 Access Token' -AsSecureString)).Password
$body = @{
    householdId = '<Haushalts-ID>'
    title = 'Bad putzen'
    notes = 'Dusche und Spiegel reinigen'
} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri 'http://localhost:8081/api/ai/chores/suggest-title' `
    -Headers @{ Authorization = "Bearer $accessToken" } -ContentType 'application/json; charset=utf-8' -Body $body
```

Der Endpunkt liefert beispielsweise
`{"suggestedTitle":"Badezimmer gründlich reinigen","aiGenerated":true}`.
Die Haushalts-ID ist auf 128 Zeichen begrenzt, der Titel auf 120 und die
optionalen Notizen auf 1000. In REAL muss der Benutzer aktives WG-Mitglied
sein. DEMO akzeptiert den konfigurierten Auth0-Subject. An das Gateway gehen
ausschliesslich Titel und Notizen.

Bei fehlendem Kursschlüssel, Modellfehler oder ungültiger Modellantwort
liefert der Endpunkt den Originaltitel mit `aiGenerated: false`. Ein Vorschlag
speichert keine Aufgabe. `.\mvnw.cmd clean verify` läuft ohne Kursschlüssel
und prüft die Modellantworten mit Mocks.

### KI-Chat – Aufgaben, Einkauf und Finanzen

`POST /api/ai/chat` erwartet einen Auth0-Access-Token und einen JSON-Body.
In REAL braucht der angemeldete Benutzer eine aktive Mitgliedschaft in der
angegebenen WG. In DEMO gilt der konfigurierte Auth0-Subject. Die Haushalts-ID
ist auf 128 Zeichen begrenzt, die Nachricht auf 2000 Zeichen. Für einen neuen
Chat erzeugst du eine UUID. Verwende für weitere Nachrichten im selben Chat
dieselbe `conversationId`.

```json
{
  "householdId": "<Haushalts-ID>",
  "conversationId": "2492b6d2-9168-4e2b-b755-6e3b8fd16638",
  "message": "Welche Aufgaben sind noch offen?"
}
```

```json
{ "reply": "Offen ist die Aufgabe «Küche reinigen»." }
```

| Bereich | Beispiel | Filter und Ergebnis |
| --- | --- | --- |
| Aufgaben | «Welche Aufgaben zum Bad hat Luca erledigt?» | `OPEN`, `ASSIGNED` oder `DONE`, Stichwort in Titel oder Notizen und zugewiesenes Mitglied. |
| Einkauf | «Wer hat die Hafermilch gekauft?» | Artikelname, `OPEN` oder `BOUGHT` und bei Käufen der Käufer. Offene Artikel gehören zur gemeinsamen Liste. Kaufzeit und Käufer erscheinen, soweit sie gespeichert sind. |
| Finanzen | «Wie viel schuldet mir Luca noch?» | Entspricht *Owed to me*, gefiltert nach Luca. Dazu kommen eigene offene Anteile (*My debts*), bezahlte Anteile und erfasste Ausgaben samt sichtbaren Anteilen. |

Die Suche löst Namen innerhalb der geprüften WG auf. Sie akzeptiert den
vollständigen Namen oder einen eindeutigen Vornamen. In REAL beziehen sich
«meine» und «mir» auf die aktive Mitgliedschaft aus Auth0. In DEMO fragt der
Chat bei solchen Fragen nach dem Namen. Zuordnungen zu deaktivierten Mitgliedern
bleiben bei historischen Einträgen sichtbar.

Jedes lesende Tool liefert bis zu zehn Treffer und kennzeichnet eine gekürzte
Liste. Finanzsummen werden aus allen passenden Datensätzen in ganzen Rappen
berechnet. Bei Anteilen müssen sowohl die zugehörige Ausgabe als auch das
Mitglied des Anteils zur WG gehören. «Schuldet mir» meint offene Anteile anderer
Mitglieder an Ausgaben, die ich erfasst habe.

Das ZHAW-Gateway erhält Chatnachrichten, den kurzen Gesprächsverlauf und die
für die Antwort benötigten Trefferdaten. Die geprüfte Haushalts-ID und die
verifizierte Member-ID bleiben serverseitig.

Der Chat nutzt die Chat Completions API. Für Tool Calling mit `gpt-6-luna`
setzt er `reasoning_effort=none`. Mit `OPENAI_MODEL` kannst du ein anderes
Modell mit kompatibler Tool-Calling-Konfiguration wählen. Der Chat benötigt
`OPENAI_API_KEY`. Bei fehlendem Key antwortet er mit `503`, bei einer leeren
oder fehlgeschlagenen Modellantwort mit `502`.

Starte für einen lokalen Test REAL auf Port 8081 oder DEMO auf Port 8080.
Importiere die [Postman-Sammlung](doc/ai-chore-suggestions.postman_collection.json)
und setze `baseUrl`, `accessToken`, `householdId` und `conversationId`. Sende
den Request **KI-Chat** und passe das Feld `message` für die drei Bereiche an.

Der Server hält pro Auth0-Subject, Haushalt und UUID die letzten drei
erfolgreichen Frage-Antwort-Paare im Arbeitsspeicher. Es werden höchstens 128
Konversationen gehalten. Der Verlauf ist nach 30 Minuten ohne erfolgreiche
Antwort, nach Verdrängung durch andere Konversationen oder bei einem Neustart
nicht mehr verfügbar.

### Mit KI erstellen

`POST /api/ai/drafts` erzeugt mit dem bestehenden Auth0-Access-Token einen
bearbeitbaren Entwurf. Der JSON-Request enthält `householdId`, `type` (`CHORE`,
`SHOPPING` oder `EXPENSE`) und `instruction` (bis zu 2000 Zeichen).

```json
{
  "householdId": "<Haushalts-ID>",
  "type": "CHORE",
  "instruction": "Küche putzen bis Sonntag, 5 Punkte"
}
```

Die Antwort enthält `type`, `draft`, `missingFields` und `messages`.
`EXPENSE` liefert den CHF-Betrag als Dezimaltext. Schreibe den Betrag eindeutig
in die Beschreibung, etwa «CHF 23.40». Die Beteiligten werden anhand der
erwähnten Namen aus der aktuellen WG aufgelöst. Ein vorgeschlagenes heutiges
Datum bezieht sich auf `Europe/Zurich` und kann in der Vorschau übernommen werden.

Die Generierung führt keine Schreiboperation aus. Die ausdrückliche Bestätigung
im SvelteKit-Frontend ruft den vorhandenen Erstellungsendpunkt auf. Die Aufteilung
und Speicherung der Ausgabenanteile übernimmt wie bisher `ExpenseService`.

## Wetter und Haushaltstipps

Das Dashboard zeigt das aktuelle Wetter, drei Prognosetage und den heutigen Haushaltstipp. Die Seite `/weather` zeigt alle fünf Tage. Der Browser lädt beide Ansichten über den authentifizierten SvelteKit-Proxy `/api/weather`. Das Backend prüft den WG-Zugriff vor dem Lesen der Daten und ruft Open-Meteo mit zwei Spring WebClients auf.

`GET /api/households/{householdId}/weather` liefert `location`, `current`, fünf Einträge in `forecast`, `updatedAt` und `source`. Der Ortsname, eine vierstellige PLZ oder die Kombination aus beiden kommt aus `Household.place`, z. B. `Winterthur`, `Zürich`, `8400` oder `8400 Winterthur`. Die [Ortssuche](https://open-meteo.com/en/docs/geocoding-api) erhält nur den Ortsnamen oder die PLZ und `countryCode=CH`. Die [Wetter-API](https://open-meteo.com/en/docs) erhält Koordinaten und Prognoseparameter. Der Ortsname wird nach vereinheitlichter Schreibweise gegen die englischsprachigen Suchergebnisse geprüft. Verwende bei abweichenden Ortsnamen die PLZ.

Temperaturen sind in °C, Wind und Böen in km/h, Niederschlag in mm, Neuschnee in cm und Luftfeuchtigkeit sowie Niederschlagswahrscheinlichkeit in %. Fehlende Messwerte bleiben `null`. `current.observedAt` ist der Beobachtungszeitpunkt mit lokalem Offset. `updatedAt` ist der Abrufzeitpunkt in UTC. `location.timezone` gibt die Wetterzeitzone an. Status `400` steht für ungültige IDs, `401` für ungültige oder fehlende JWTs, `403` für fehlenden Zugriff, `404` für einen fehlenden Haushalt nach der Zugriffsprüfung, `422` für einen fehlenden, unbekannten oder mehrdeutigen Ort und `503` für einen Wetterdienstfehler. Die Wetterfehler liefern einen stabilen `code` und eine Meldung. REAL verlangt eine aktive Mitgliedschaft. DEMO verlangt den konfigurierten Auth0-Subject.

Optionale Variablen für beide Backend-Instanzen

| Variable | Standard |
| --- | --- |
| `OPEN_METEO_GEOCODING_BASE_URL` | `https://geocoding-api.open-meteo.com` |
| `OPEN_METEO_FORECAST_BASE_URL` | `https://api.open-meteo.com` |
| `OPEN_METEO_TIMEOUT_SECONDS` | `5` pro externem Aufruf |
| `OPEN_METEO_GEOCODING_CACHE_TTL_SECONDS` | `86400` |
| `OPEN_METEO_FORECAST_CACHE_TTL_SECONDS` | `1800` |

Pro Instanz speichern zwei In-Memory-Caches jeweils bis zu 128 erfolgreiche Orts- bzw. Wetterantworten. Gleichzeitige Aufrufe mit demselben Schlüssel teilen sich den laufenden Abruf. Ein Wechsel des Haushaltsorts verwendet den neuen Ort. Nach lokalem Mitternacht verlangt die nächste Anfrage eine neue Prognose. Fehler werden beim nächsten Versuch erneut geprüft.

Die Haushaltstipps folgen festen Regeln. Bei Gewitter, Wind ab 40 km/h oder Böen ab 60 km/h hat das Sichern loser Gegenstände Vorrang. Danach folgen Hinweise zu Schnee und zu Arbeiten drinnen bei Regen, ab 60 % Niederschlagswahrscheinlichkeit oder ab 1 mm Niederschlag. Bei unter 30 % und unter 1 mm, Wind unter 25 km/h und Böen unter 40 km/h kommen je nach Temperatur Wäsche trocknen (ab 18 °C), lüften (ab 10 °C) oder Arbeiten draussen infrage. Fehlen die relevanten Werte, erscheint ein allgemeiner Planungshinweis. Die Tipps sind informelle Haushaltsempfehlungen.

### Lokal prüfen

Importiere [die Wetter-Collection](doc/weather.postman_collection.json). Rufe zuerst die Ortssuche für Winterthur auf und übernimm Breiten- und Längengrad in `latitude` und `longitude`. Prüfe danach den Forecast-Request und den Roomies-Request mit einem Auth0-Access-Token im lokalen Postman-Environment. REAL läuft lokal auf `8081`, DEMO auf `8080`. Nutze die `id` aus `GET /api/households` des jeweiligen Backends.

| Roomies-Request | Erwartetes Ergebnis |
| --- | --- |
| REAL mit aktiver Mitgliedschaft, bekannter Ort | `200` mit fünf lokalen Kalendertagen |
| REAL mit fremder WG oder inaktivem Member | `403` |
| DEMO mit autorisiertem Demo-Subject | `200` für eine Demo-WG mit bekanntem Ort |
| Haushalt mit unbekanntem Ort in lokalen Testdaten | `422` |
| Fehlender Bearer-Token | `401` |
| Lokal unerreichbarer Provider, z. B. Forecast-URL `http://127.0.0.1:1` und neu gestartetes Backend | `503` |

Die Gratis-API ist für nichtkommerzielle Nutzung vorgesehen und laut Anbieter auf 600 Abrufe pro Minute, 5'000 pro Stunde, 10'000 pro Tag und 300'000 pro Monat begrenzt. Roomies zeigt [Open-Meteo](https://open-meteo.com/), [GeoNames](https://www.geonames.org/) und [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) in beiden Wetteransichten an. Siehe [Open-Meteo Nutzungsbedingungen](https://open-meteo.com/en/terms) und [Tarifübersicht](https://open-meteo.com/en/pricing).

Azure kann die bestehenden Deployments für beide Backends und das Frontend mit den Standardwerten verwenden. Erforderlich ist HTTPS-Zugriff der Backends auf beide Open-Meteo-Hosts. API-Schlüssel und zusätzliche Azure-Ressourcen sind für die Gratis-API nicht erforderlich. Die Caches starten mit jeder Backend-Instanz leer.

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

## REAL-Backend auf Azure bereitstellen

1. Erstelle im Azure-Portal die Ressourcengruppe `roomies` und darin den
   Linux App Service Plan `roomies-f1` in **Austria East** mit Tarif
   **F1 (Free)**. Erstelle im selben Plan die Web App `roomies-real-backend`
   mit **Publish: Container** und deaktivierter Sidecar-Unterstützung.
   Falls Azure beim Erstellen bereits ein Image verlangt, wähle das
   Quickstart-Image aus dem Portal. Der erste Workflow-Lauf setzt das Roomies-Image.
   Prüfe die Verfügbarkeit von **F1** in **Austria East** für dein Abonnement.
2. Aktiviere in der Web App unter **Konfiguration → Allgemeine Einstellungen**
   **SCM Basic Auth Publishing Credentials**. Setze die App-Einstellungen
   unten und speichere sie. Lade danach unter **Übersicht** das
   Veröffentlichungsprofil herunter.
3. Lege im Backend-Repository auf GitHub unter **Settings → Secrets and
   variables → Actions → New repository secret** diese beiden Secrets an.

   | Secret | Wert |
   | --- | --- |
   | `AZURE_WEBAPP_NAME` | `roomies-real-backend` |
   | `AZURE_WEBAPP_PUBLISH_PROFILE` | Vollständiger XML-Inhalt der heruntergeladenen Datei |

### Azure-App-Einstellungen und GHCR-Zugriff

Trage die Werte im Azure-Portal unter **Web App → Einstellungen →
Umgebungsvariablen → App-Einstellungen** ein und speichere sie.

| Einstellung | Wert |
| --- | --- |
| `ROOMIES_MODE` | `REAL` |
| `ROOMIES_DB_NAME` | `RoomiesReal` |
| `MONGODB_URI` | Bestehende MongoDB-Atlas-URI ohne umschliessende Anführungszeichen |
| `AUTH0_DOMAIN` | Bestehender Auth0-Hostname ohne `https://` und ohne abschliessenden Schrägstrich |
| `AUTH0_AUDIENCE` | Bestehende API-Audience, `https://api.roomies.example` |
| `WEBSITES_PORT` | `8080`, passend zum Standardport des Backends |
| `WEBSITE_WEBDEPLOY_USE_SCM` | `true` für das Linux-Veröffentlichungsprofil |

Bei einem privaten GHCR-Paket benötigt Azure zusätzlich die folgenden
App-Einstellungen. Erstelle den Personal Access Token (classic) mit
`read:packages` für ein GitHub-Konto mit Lesezugriff auf das Paket.

| Einstellung | Wert |
| --- | --- |
| `DOCKER_REGISTRY_SERVER_URL` | `https://ghcr.io` |
| `DOCKER_REGISTRY_SERVER_USERNAME` | GitHub-Benutzername des Token-Inhabers |
| `DOCKER_REGISTRY_SERVER_PASSWORD` | Personal Access Token (classic) |

GitHub Actions verwendet zum Pushen das automatisch bereitgestellte
`GITHUB_TOKEN`. Der persönliche GHCR-Token dient dem späteren Pull durch App Service.

### Deployment starten und prüfen

Sobald die Workflow-Datei im Standardbranch liegt, wähle auf GitHub
**Actions → Deploy Roomies REAL to Azure App Service → Run workflow** und den
gewünschten Branch. Der Workflow veröffentlicht das Image als
`ghcr.io/blobyt1/roomies:<commit-sha>` und setzt denselben Tag in der Web App.
Öffne den Lauf unter **Actions**, um den Build, den GHCR-Push und den
Deployment-Schritt einzusehen.

Aktiviere bei Bedarf im Azure-Portal **App Service logs** für das Dateisystem.
Prüfe den Image-Pull unter **Deployment Center → Logs** und den Anwendungsstart
unter **Monitoring → Log stream**. Bei einem Pull-Fehler prüfe den Image-Tag
und den Lesezugriff des Registry-Kontos. Bei einem Startfehler prüfe
Datenbankzuordnung, Atlas-Erreichbarkeit und Port 8080. Bei JWT-Fehlern prüfe
Auth0-Hostname und Audience. Ein Aufruf von `/api/onboarding/memberships` auf
der Web-App-Adresse soll ohne Token HTTP 401 liefern.

Wenn F1 die App wegen Inaktivität entlädt, pausieren geplante
ChoreRotations bis zum nächsten Start.

## DEMO-Backend auf Azure bereitstellen

Verwende die Web App `roomies-demo-backend` in der Ressourcengruppe `roomies`
und im bestehenden Linux-App-Service-Plan **F1 (Free)** in **Austria East**.
Die App verwendet den klassischen Container-Modus mit Port 8080.

Trage unter **Web App → Einstellungen → Umgebungsvariablen → App-Einstellungen**
die DEMO-Werte ein und speichere sie.

| Einstellung | Wert |
| --- | --- |
| `ROOMIES_MODE` | `DEMO` |
| `ROOMIES_DB_NAME` | `Roomies` |
| `ROOMIES_DEMO_SUB` | Vollständiger, bereits autorisierter Auth0-Subject aus der lokalen DEMO-Konfiguration |
| `MONGODB_URI` | Bestehende MongoDB-Atlas-URI ohne umschliessende Anführungszeichen |
| `AUTH0_DOMAIN`, `AUTH0_AUDIENCE` | Bestehender Auth0-Hostname und bestehende API-Audience |
| `WEBSITES_PORT` | `8080` |
| `WEBSITE_WEBDEPLOY_USE_SCM` | `true` |

Verwende bei privatem Paket die oben beschriebenen
[GHCR-App-Einstellungen](#azure-app-einstellungen-und-ghcr-zugriff).
Der dort hinterlegte PAT benötigt Lesezugriff auf das DEMO-Paket.

Aktiviere **SCM Basic Auth Publishing Credentials** an der DEMO-Web-App und
lade unter **Übersicht** ihr Veröffentlichungsprofil herunter. Hinterlege im
GitHub-Repository unter **Settings → Secrets and variables → Actions**
folgende Repository-Secrets.

| Secret | Wert |
| --- | --- |
| `AZURE_DEMO_WEBAPP_NAME` | `roomies-demo-backend` |
| `AZURE_DEMO_WEBAPP_PUBLISH_PROFILE` | Vollständiger XML-Inhalt von `roomies-demo-backend.PublishSettings` |

Sobald der Workflow im Standardbranch liegt, wähle auf GitHub **Actions →
Deploy Roomies DEMO to Azure App Service → Run workflow**. Der Workflow prüft
den Zielnamen und das Profil vor dem Build. Er baut das bestehende Dockerfile
und veröffentlicht `ghcr.io/blobyt1/roomies-demo:<commit-sha>`. Das separate
DEMO-Paket schützt die von REAL verwendeten Tags vor Überschreiben.
Prüfe den Lauf unter **Actions** und bei Bedarf den **Log stream** der DEMO-App.
