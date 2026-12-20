# Wöchentliche Chore-Rotation

Eine `ChoreRotation` in der Collection `choreRotation` beschreibt einen Wochenplan.
Jede Ausführung wird als eigenes Dokument in der bestehenden Collection `chore`
gespeichert. `rotationId` verbindet eine Ausführung mit ihrem Plan. Bei bisherigen
einmaligen Chores bleibt dieses neue Feld `null`; eine Datenmigration ist nicht nötig.
Die bestehenden Statuswerte `OPEN`, `ASSIGNED`, `DONE` bleiben unverändert.

## Endpunkte und Postman

Die Beispiele setzen einen lokal gestarteten Backend-Server voraus. In Postman
eine Variable `baseUrl` mit `http://localhost:8080` setzen. Vorhandene Household-
und Member-IDs aus den bestehenden GET-Endpunkten oder MongoDB Compass verwenden.
Die Member müssen zur angegebenen WG gehören.

### Rotation erstellen

`POST {{baseUrl}}/api/chore-rotations`

Body: **raw → JSON**, Header `Content-Type: application/json`:

```json
{
  "title": "WC reinigen",
  "points": 2,
  "notes": "Auch Waschbecken und Spiegel reinigen.",
  "householdId": "HOUSEHOLD_ID",
  "weekday": "MONDAY",
  "memberIds": ["ANNA_MEMBER_ID", "LUCA_MEMBER_ID", "MAX_MEMBER_ID", "SARAH_MEMBER_ID"]
}
```

`notes` ist optional; fehlende oder explizit auf `null` gesetzte Notizen werden als
`""` gespeichert. `weekday` akzeptiert die englischen `DayOfWeek`-Werte `MONDAY`
bis `SUNDAY`. Mindestens zwei unterschiedliche Member sind nötig; doppelte IDs,
leere IDs und Members einer anderen WG ergeben HTTP 400.

Der Server liefert HTTP **201** und den gespeicherten Plan. Dieser enthält
`orderedMemberIds` in exakt der angegebenen Reihenfolge, `nextMemberIndex: 0`,
`nextDueDate`, `currentChoreId`, `active: true` und eine technische `version`.
Clients setzen diese Verwaltungsfelder nicht selbst.

Ist heute bereits der konfigurierte Wochentag in **Europe/Zurich**, entsteht sofort
eine Chore mit Status `ASSIGNED` für das erste Member. Ihre ID steht in
`currentChoreId`. Ansonsten bleibt dieser Verweis bis zum Fälligkeitstag `null`.

Ungültige Pflichtfelder oder Wochentage: **400**. Nicht existierende WG oder
nicht existierendes Member: **404**. Weitere Felder wie ein eigener Status oder
Rotationsindex sind nicht Bestandteil des Create-DTO.

### Rotationen einer WG lesen

`GET {{baseUrl}}/api/chore-rotations?householdId=HOUSEHOLD_ID`

HTTP **200** mit der Liste, beziehungsweise `[]`, wenn die vorhandene WG keine
Rotationen hat. Fehlender oder leerer Parameter: **400**; unbekannte WG: **404**.

### Generierte Chores lesen und abschliessen

```http
GET {{baseUrl}}/api/chores?householdId=HOUSEHOLD_ID
GET {{baseUrl}}/api/chores/CHORE_ID
PUT {{baseUrl}}/api/chores/CHORE_ID/complete?memberId=ASSIGNED_MEMBER_ID
GET {{baseUrl}}/api/chores/aggregation/status?householdId=HOUSEHOLD_ID
```

Der PUT benötigt **keinen Body**. Erfolgreicher Abschluss liefert HTTP **200** mit
`DONE` und `completedAt`. Falsches Member, falsche WG oder wiederholter Abschluss:
**400**. Unbekannte Chore-/Member-ID: **404**. Die bisherigen Chore-Endpunkte und
Filter bleiben erhalten. Die Aggregation zählt gespeicherte einmalige und
wiederkehrende Chore-Ausführungen; Rotationspläne selbst werden nicht mitgezählt.

## Termine und Reihenfolge

- Die erste Fälligkeit ist der nächste konfigurierte Wochentag einschliesslich heute.
- Ein Scheduler prüft täglich um **00:00 Europe/Zurich** und zusätzlich beim
  vollständigen Anwendungsstart. Die Anwendung muss dafür laufen.
- Vor Fälligkeit wird keine aktive Chore angelegt. Ein Plan hat höchstens eine
  noch nicht abgeschlossene Ausführung.
- Solange diese offen beziehungsweise zugewiesen ist, bleiben Member und
  Ausführung unverändert, auch über mehrere Wochen.
- Nach erfolgreichem Abschluss wird der Index um eins erhöht; nach dem letzten
  Member beginnt er bei null. `currentChoreId` wird geleert.
- Der nächste Termin ist der konfigurierte Wochentag **strikt nach dem tatsächlichen
  Abschlussdatum**, niemals einfach `completedAt + 7 Tage`.
- Beispiel Montag: Abschluss Montag, Dienstag, Mittwoch oder Sonntag derselben
  Woche führt zum folgenden Montag. Ein mehrere Wochen verspäteter Abschluss
  führt zum ersten Montag nach diesem verspäteten Abschluss.
- War die Anwendung länger aus und es gab noch keine reservierte Ausführung,
  entsteht beim nächsten Lauf nur **eine** Chore zum zuletzt erreichten geplanten
  Wochentag. Verpasste Wochen erzeugen keine Nachholserie und überspringen keine
  Members. Eine bereits reservierte Ausführung behält ihren ursprünglichen Termin.

Wiederkehrende Chores speichern `completedAt` als lokale Zürcher Zeit. Für normale
Chores bleibt der bisherige Abschlussweg unverändert. Das ist keine neue Regel
zur Punkteberechnung oder Pünktlichkeitsbewertung.

## Schutz vor Duplikaten und Wiederaufnahme

Der Plan wird zuerst mit einer `currentChoreId` reserviert. `@Version` verhindert,
dass zwei Prozesse denselben alten Plan unabhängig fortschreiben. Jede Ausführung
hat eine deterministische String-ID:

```text
rotation:<ROTATION_ID>:<YYYY-MM-DD>
```

MongoDBs vorhandener eindeutiger `_id`-Index sichert das anschliessende `insert`
ab. Bei konkurrierendem Insert wird die vorhandene Chore gelesen; `save` oder
Upsert werden hier bewusst nicht verwendet, damit historische Daten erhalten bleiben.
Ein zusätzlicher Index oder eine Migration bestehender Chores ist nicht nötig.

Der Abschluss einer wiederkehrenden Chore erfolgt atomar nur für `ASSIGNED`.
Zwei gleichzeitige Abschlüsse können dadurch weder `completedAt` überschreiben
noch den Rotationsindex doppelt erhöhen. Der Controller behält seine bestehenden
Member-/WG-Prüfungen über den ChoreService bei.

Die beiden Collections werden nicht mit einer gemeinsamen Transaktion geschrieben.
Nach einem Abbruch zwischen Reservierung und Insert erzeugt der nächste Schedulerlauf
dieselbe Ausführung. Nach einem Abbruch zwischen Chore-Abschluss und Plan-Update
stellt er die Metadaten anhand des gespeicherten Abschlusszeitpunkts wieder her.
Ein Konflikt wird beim nächsten Lauf erneut geprüft. Diese Wiederaufnahme setzt
unveränderte, konsistente Datensätze und bestätigte MongoDB-Schreiboperationen voraus.

## Manuell in Postman und MongoDB Compass prüfen

1. Eine Test-WG und mindestens zwei Members dieser WG auswählen.
2. Eine Rotation mit **heutigem** Wochentag erstellen. HTTP 201 prüfen.
3. In Compass `choreRotation` nach `{ "householdId": "HOUSEHOLD_ID" }` filtern.
   Reihenfolge, Index 0, `nextDueDate` und `currentChoreId` kontrollieren.
4. In `chore` nach `{ "rotationId": "ROTATION_ID" }` filtern. Genau eine Chore
   erwarten: `ASSIGNED`, erstes Member, korrekte Deadline, Titel, Punkte und Notizen.
5. Das Backend zweimal neu starten. Es bleibt bei derselben einzelnen Ausführung.
6. Mit einem anderen Member abschliessen: HTTP 400; Daten bleiben unverändert.
7. Mit dem zugewiesenen Member abschliessen: HTTP 200. Die Chore bleibt mit
   Originalzuweisung und `completedAt` erhalten. Im Plan stehen Index 1, ein
   zukünftiger konfigurierter Wochentag und `currentChoreId: null`.
8. Abschluss wiederholen: HTTP 400; Zeitstempel und Index ändern sich nicht.
9. Eine weitere Rotation mit einem zukünftigen Wochentag erstellen. Zunächst
   darf dafür keine Chore existieren. Am Fälligkeitstag prüft der Scheduler
   automatisch; alternativ das Backend an diesem Tag neu starten.
10. Für einen beschleunigten **lokalen Testplan** kann man in Compass bei einem
    wartenden Plan ohne `currentChoreId` das vorhandene BSON-Datumsfeld
    `nextDueDate` auf einen vergangenen Termin setzen und das Backend neu starten.
    Der Scheduler normalisiert auf den zuletzt erreichten konfigurierten Wochentag
    und erstellt nur eine Ausführung für das nächste Member. Das manipulierte
    Datum simuliert einen Ausfall; keine historischen Chores verändern.
11. Mit einer unfertigen Chore weitere Neustarts durchführen: keine neue Chore,
    kein Memberwechsel. Die vollständige Runde einschliesslich Rückkehr zum
    ersten Member zusätzlich mit den automatisierten Tests prüfen.
12. Die bisherige Status-Aggregation und eine einmalige Chore über POST, Assign
    und Complete prüfen. Eine einmalige Chore hat `rotationId: null` und verändert
    keine Rotation.

Die ISO-Darstellung von BSON-Datumsfeldern in Compass kann UTC anzeigen. Die
Java-Planung erfolgt über `LocalDate` und eine Uhr mit `Europe/Zurich`.

## Tests und Grenzen

`ChoreRotationServiceTests` prüft Eingaben, Reihenfolge, Wraparound, Zürcher
Tagesgrenze, Termine einschliesslich Sommer-/Winterzeitwechseln, verpasste Wochen,
unfertige Instanzen, simulierte konkurrierende Writes und Wiederaufnahme nach
Unterbrechungen. `ChoreRotationControllerTests` prüft mit MockMvc HTTP-Mappings,
JSON-Bindung sowie die bisherigen Chore-Routen. Repositories und MongoTemplate sind
gemockt; diese Tests beweisen keine tatsächlich ausgeführte MongoDB-Persistenz oder
Parallelität im Datenbankserver. Die bestehende Aggregationspipeline bleibt unverändert.

Beispiel für die fokussierten Tests:

```powershell
.\mvnw.cmd '-Dmaven.compiler.proc=full' '-Dtest=ChoreRotationServiceTests,ChoreRotationControllerTests' test
```

Der bestehende Spring-Kontexttest deaktiviert den Scheduler ausdrücklich, damit
ein Teststart keine Rotationen in einer konfigurierten Datenbank verarbeitet.
Für einen Kontexttest ohne Atlas-Zugang kann eine lokale Test-URI übergeben werden:

```powershell
.\mvnw.cmd '-Dmaven.compiler.proc=full' '-Dspring.mongodb.uri=mongodb://localhost:27017/roomies-context-test?serverSelectionTimeoutMS=1000' test
```

Der Kontexttest führt keine Repository-Abfragen aus. Eine fehlende lokale MongoDB
kann daher eine Verbindungswarnung erzeugen, ohne einen Persistenztest darzustellen.
Falls der vorhandene Windows-Wrapper scheitert, dasselbe Kommando mit dem lokal
installierten beziehungsweise gecachten `mvn.cmd` ausführen.

Ohne Auth0 bleiben die Endpunkte ausschliesslich für lokale Entwicklung bestimmt.
Das clientseitig angegebene `memberId` ist weiterhin keine sichere Identität.
Bearbeiten/Löschen von Plänen, Member-Löschung, verteilte Transaktionen und weitere
Statuswerte gehören nicht zu diesem Issue. Pläne nicht während laufender Verarbeitung
manuell verändern. Die Wiederaufnahme erfolgt beim nächsten täglichen Lauf oder
Neustart; es gibt keinen zusätzlichen öffentlichen Scheduler-Endpunkt.
