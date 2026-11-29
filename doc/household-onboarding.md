# WG-Onboarding in REAL

Die Beispiele verwenden `http://localhost:8081`. In Postman unter
**Authorization → Bearer Token** einen gültigen Auth0-Access-Token für
`https://api.roomies.example` setzen. Für POST mit JSON-Body ausserdem
`Content-Type: application/json` verwenden.

| Methode | Pfad | Erfolgsstatus |
| --- | --- | --- |
| POST | `/api/onboarding/households` | 201 |
| POST | `/api/onboarding/join` | 201 |
| GET | `/api/onboarding/memberships` | 200 |
| POST | `/api/onboarding/households/{id}/join-code/rotate` | 200 |

## Haushalt gründen

`POST /api/onboarding/households` erwartet die Angaben zur WG und zum Profil.

```json
{
  "name": "WG Stadtgarten",
  "address": "Beispielstrasse 10",
  "place": "Winterthur",
  "displayName": "Anna",
  "email": "anna@example.org"
}
```

Die Antwort enthält den Haushalt, die eigene ADMIN-Mitgliedschaft und den ersten
Einladungscode.

```json
{
  "household": {
    "id": "6650ab111111111111111111",
    "name": "WG Stadtgarten",
    "address": "Beispielstrasse 10",
    "place": "Winterthur"
  },
  "membership": {
    "householdId": "6650ab111111111111111111",
    "householdName": "WG Stadtgarten",
    "memberId": "6650ab222222222222222222",
    "memberName": "Anna",
    "role": "ADMIN"
  },
  "joinCode": {
    "code": "8f64cda04deb4fab904e46e1ac35b041",
    "expiresAt": "2026-12-29T10:00:00Z"
  }
}
```

## Bestehender WG beitreten

`POST /api/onboarding/join` mit dem Access-Token der beitretenden Person senden.

```json
{
  "joinCode": "8f64cda04deb4fab904e46e1ac35b041",
  "displayName": "Luca",
  "email": "luca@example.org"
}
```

Die Antwort enthält `household` wie beim Gründungs-POST und die eigene neue
`membership` mit Rolle `MEMBER`.

```json
{
  "household": {
    "id": "6650ab111111111111111111",
    "name": "WG Stadtgarten",
    "address": "Beispielstrasse 10",
    "place": "Winterthur"
  },
  "membership": {
    "householdId": "6650ab111111111111111111",
    "householdName": "WG Stadtgarten",
    "memberId": "6650ab333333333333333333",
    "memberName": "Luca",
    "role": "MEMBER"
  }
}
```

Fehlende oder ungültige Profilfelder ergeben **400**. Ein unbrauchbarer, abgelaufener
oder ersetzter Code ergibt einheitlich **404**. Ein erneuter Beitritt mit einem noch
gültigen Code ergibt **409**, wenn die Mitgliedschaft bereits besteht.

## Eigene Mitgliedschaften abrufen

`GET /api/onboarding/memberships` liefert die eigenen Einträge mit `householdId`,
`householdName`, `memberId`, `memberName` und `role`. Ohne Mitgliedschaften ist
die Antwort `[]`.

## Code ersetzen

Als ADMIN `POST /api/onboarding/households/6650ab111111111111111111/join-code/rotate`
ohne Body senden. Die ID stammt aus `household.id` der Gründungsantwort oder
`householdId` der Mitgliedschaftsliste. Die Antwort enthält den neuen Code und
Ablaufzeitpunkt.

```json
{
  "code": "a975e7e81aaa43bbace1712a6e25fd39",
  "expiresAt": "2026-12-30T10:00:00Z"
}
```

Als MEMBER oder mit einem Konto ohne ADMIN-Mitgliedschaft in dieser WG ergibt dieser
Aufruf **403**. Zum Testen der Sperre des alten Codes kann ein noch unbeteiligtes
Konto zuerst den alten Code senden und **404** erwarten. Der neue Code ergibt
anschliessend **201**.

## Speicherung und Betrieb

- Das Backend übernimmt `auth0UserId` aus der geprüften JWT-`sub`. Name und E-Mail
  sind Profilangaben aus dem Body. Die Gründung weist `ADMIN` zu und der Beitritt
  `MEMBER`. Dieselbe Identität kann eine Mitgliedschaft pro WG haben.
- `SecureRandom` erzeugt 16 zufällige Bytes. Der Code besteht aus 32 Hex-Zeichen.
  Bei Eingabe werden äussere Leerzeichen entfernt und Grossbuchstaben normalisiert.
  MongoDB speichert den SHA-256-Hash und den Ablaufzeitpunkt. Die Laufzeit lässt sich
  über `ROOMIES_JOIN_CODE_VALIDITY` einstellen und beträgt standardmässig `30d`.
  Klartext steht ausschliesslich in den Antworten zur Gründung und zum Ersetzen.
- In REAL richtet der Start zwei partielle Unique-Indizes ein, für
  `member(auth0UserId, householdId)` und `household(joinCodeHash)`. Bestehende
  Dokumente ohne das jeweilige String-Feld bleiben kompatibel. Der MongoDB-Benutzer
  benötigt Rechte für die Indizes in `RoomiesReal`. Bereits vorhandene doppelte
  verknüpfte Mitgliedschaften würden den Indexaufbau und damit den Start stoppen.
  [MongoDB-Referenz zu partiellen Indizes](https://www.mongodb.com/docs/manual/core/index-partial/)
- Die Gründung speichert WG und ersten ADMIN in einer MongoDB-Transaktion. Ein
  Beitritt verbindet die Prüfung des gültigen Codes mit einem Schreibzugriff auf
  dasselbe Haushaltsdokument und dem Member-Insert in einer Transaktion. Das
  serialisiert den Beitritt mit dem Ersetzen des Codes. MongoDB benötigt dafür
  ein Replica Set oder einen unterstützten Sharded Cluster.
  [MongoDB-Referenz zu Transaktionen](https://www.mongodb.com/docs/manual/core/transactions/)

Ohne gültigen Token geben beide Umgebungen **401** zurück. Für gültige Tokens
erlaubt REAL derzeit nur die vier angegebenen Methoden und Pfade. Die bisherigen
REAL-Routen liefern **403**, bis die WG-Autorisierung umgesetzt ist. DEMO behält
die bisherige Auth0-Zugriffsregel und sperrt die neuen Onboarding-Routen.
