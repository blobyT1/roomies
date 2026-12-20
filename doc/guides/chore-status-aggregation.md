# Chore-Status pro Haushalt aggregieren

Die Aggregation fasst ausschliesslich die Chores eines angefragten Haushalts nach
ihrem vorhandenen Status zusammen. Sie zählt Aufgaben und sammelt deren IDs;
es werden keine Punkte oder Scores berechnet und keine Dokumente verändert.

## Postman

```http
GET http://localhost:8080/api/chores/aggregation/status?householdId=<Household-ID>
```

Unter **Params** den Schlüssel `householdId` und die ID eines vorhandenen
Households eintragen. Ein Request-Body ist nicht nötig.

Beispiel für einen Haushalt mit genau zwei offenen Aufgaben:

```json
[
  {
    "id": "OPEN",
    "count": 2,
    "choreIds": ["<Chore-ID-A>", "<Chore-ID-B>"]
  }
]
```

`id` ist hier der gruppierte Status, keine Chore-ID. Nur vorhandene Statusgruppen
werden zurückgegeben. Die Reihenfolge der Gruppen und IDs ist nicht festgelegt.

| Fall | Erwartete Antwort |
| --- | --- |
| Vorhandener Haushalt mit Chores | `200` mit Statusgruppen |
| Vorhandener Haushalt ohne Chores | `200` mit `[]` |
| Parameter fehlt, ist leer oder enthält nur Leerzeichen | `400` |
| Haushalt existiert nicht | `404` |

## Pipeline in MongoDB Compass prüfen

In der Datenbank **Roomies** die Collection **chore** öffnen und unter
**Aggregations** diese Pipeline verwenden. Den Platzhalter durch eine echte
Household-ID ersetzen; `householdId` ist im Dokument ein String.

```json
[
  {
    "$match": {
      "householdId": "<Household-ID>"
    }
  },
  {
    "$group": {
      "_id": "$status",
      "count": { "$sum": 1 },
      "choreIds": { "$push": { "$toString": "$_id" } }
    }
  }
]
```

- `$match` grenzt die Daten vor der Gruppierung auf den Haushalt ein.
- `$group` bildet eine Gruppe pro vorhandenem Status.
- `$sum: 1` zählt die Dokumente pro Gruppe.
- `$push` sammelt die IDs; `$toString` wandelt auch ObjectIds in Strings um.
- Compass zeigt den Gruppenschlüssel als `_id`; die API bildet ihn auf das
  DTO-Feld `id` ab. `count` wird in Java als `Long` abgebildet.

Zum Gegenprüfen in **Documents** nach `householdId` und dem jeweiligen `status`
filtern. Die Anzahl muss `count` entsprechen und die Dokument-IDs müssen genau
in `choreIds` enthalten sein. Chores anderer Haushalte dürfen nicht vorkommen.

Die Haushalt-Existenzprüfung liegt im Service. Deshalb liefert die reine Pipeline
bei einem unbekannten Haushalt ebenfalls keine Gruppen, während der REST-Endpunkt
in diesem Fall ausdrücklich `404` zurückgibt.
