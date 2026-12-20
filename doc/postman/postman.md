# Roomies API in Postman

| Collection | Lokales Backend | Dokumentierte Routen |
| --- | --- | --- |
| [Roomies REAL](roomies-real.postman_collection.json) | `http://localhost:8081` | 39, inklusive Onboarding und Super-Admin |
| [Roomies DEMO](roomies-demo.postman_collection.json) | `http://localhost:8080` | 35, inklusive direkter Testdaten-Erstellung und MongoDB-Diagnose |

Jede Collection enthält Beschreibungen, Parameter, erforderliche Bodys, Beispielantworten und Statuscode-Tests. Die Beispielantworten verwenden fiktive Daten. Der Ordner **Zugriff prüfen** enthält pro Collection zwei zusätzliche Tests für HTTP `401`.

## Lokal importieren und verwenden

1. Importiere die JSON-Dateien über **Import** in Postman und starte die gewünschten Roomies-Backends in VS Code.
2. Lege je ein lokales Environment **Roomies REAL** und **Roomies DEMO** an. Die Collections haben standardmässig die URLs aus der Tabelle. Eine Environment-Variable `baseUrl` kann diese Vorgabe überschreiben.
3. Setze `accessToken` als lokalen, unveröffentlichten Wert im aktiven Environment. Wenn du `.env.postman` verwendest, kopiere für REAL den Wert von `ROOMIES_REAL_ACCESS_TOKEN` und für DEMO den Wert von `ROOMIES_DEMO_ACCESS_TOKEN`. Die Requests übernehmen `{{accessToken}}` aus der Collection-Authentifizierung. Verwende einen gültigen Auth0-Access-Token mit der Audience `https://api.roomies.example`. Für DEMO muss der Token zur freigegebenen Auth0-ID gehören. Nach Ablauf ersetze den lokalen Wert in Postman. Beim Export einer Collection sollte der Tokenwert leer sein.
4. Trage die Ressourcen-IDs aus echten Antworten in die Collection-Variablen ein. `GET /api/households` liefert `householdId`. Die Mitgliederliste liefert `memberId` und `secondMemberId`. Für REAL liefert `GET /api/onboarding/memberships` die eigene Zuordnung. Die Antworten der Erstellungsrequests enthalten `choreId`, `shoppingItemId` oder `expenseId`. `expenseShareId` kommt aus der Liste der Ausgabenanteile.
5. Aktiviere optionale Query-Parameter bei Bedarf unter **Params**. Der Reiter **Body** zeigt die JSON-Beispiele. **Examples** zeigt Beispielantworten für typische erfolgreiche Aufrufe.

Für den Wetterrequest wähle einen Haushalt mit eindeutigem Schweizer Ort. Bei HTTP `422` mit `LOCATION_AMBIGUOUS` hilft eine Postleitzahl zusammen mit dem Ortsnamen oder die Auswahl eines anderen Haushalts.

### REAL und Super-Admin

Normale REAL-Requests verwenden die WG-Mitgliedschaft aus dem Auth0-Token. Die Super-Admin-Requests benötigen das über `ROOMIES_SUPER_ADMIN_SUB` freigeschaltete Konto. Um eine WG im Namen eines aktiven Mitglieds zu verwenden, setze `actingMemberId` und aktiviere bei der gewünschten WG-Anfrage den Header `X-Roomies-Acting-Member`. Setze `householdId` auf die WG dieses Mitglieds und `memberId` bei personenbezogenen Aktionen auf das handelnde Mitglied. [WG-Berechtigungen und Super-Admin](../guides/household-authorization.md#super-admin-in-real)

### Schreibrequests in DEMO

Erstelle zuerst einen Testhaushalt und zwei Testmitglieder in derselben WG. Setze die zurückgegebenen IDs in den Variablen. Danach kannst du Chores erstellen, zuweisen und abschliessen, Einkäufe erfassen und als gekauft markieren sowie Ausgaben aufteilen. Für eine Zahlung wählst du einen offenen Anteil aus der Liste und sendest die ID des dazugehörigen Mitglieds. Der MongoDB-Diagnose-GET schreibt einen Eintrag in die Collection `Test`.

## Lokal per CLI prüfen

Die folgenden Aufrufe prüfen die Auth0-Sperre beider Instanzen. Sie benötigen keine Tokens und melden je zwei erwartete HTTP-`401`-Antworten.

```powershell
postman collection run .\doc\postman\roomies-real.postman_collection.json --no-report-events -i "Zugriff prüfen"
postman collection run .\doc\postman\roomies-demo.postman_collection.json --no-report-events -i "Zugriff prüfen"
```

Für einen authentifizierten CLI-Lauf verwende mit `-e` eine lokale Postman-Environment-Datei mit den passenden Variablen. Wähle mit `-i "Ordner/Request"` gezielt den gewünschten Request aus. Ein Gesamtlauf führt auch Schreibrequests aus. Exportierte Environments mit Tokenwerten gehören ausserhalb des Repos. `--no-report-events` hält CLI-Berichte lokal. [Postman CLI](https://learning.postman.com/docs/postman-cli/postman-cli-run-collection/)
