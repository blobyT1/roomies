# Zahlungsstatus und Anteilssummen pro Mitglied

Die Aggregation zählt die ExpenseShares eines einzelnen Mitglieds und summiert
deren `amountShare` pro Zahlungsstatus. Sie liest nur Daten und verändert weder
Anteile noch Zahlungsbestätigungen.

## Postman

```http
GET http://localhost:8080/api/expense-shares/aggregation/payments?memberId=<Member-ID>
```

Unter **Params** den Schlüssel `memberId` und die ID eines vorhandenen Mitglieds
eintragen. Ein Request-Body ist nicht nötig.

Beispiel: zwei offene Anteile über zusammen CHF 45.50 und ein bezahlter Anteil
über CHF 30.00:

```json
[
  {
    "id": "OPEN",
    "count": 2,
    "totalAmount": 45.5
  },
  {
    "id": "PAID",
    "count": 1,
    "totalAmount": 30.0
  }
]
```

`id` bezeichnet hier den Zahlungsstatus, keine Share-ID. Nur vorhandene Gruppen
mit `OPEN` oder `PAID` werden geliefert; die Reihenfolge ist nicht festgelegt.

| Fall | Erwartete Antwort |
| --- | --- |
| Vorhandenes Mitglied mit Shares | `200` mit Statusgruppen |
| Vorhandenes Mitglied ohne Shares | `200` mit `[]` |
| Parameter fehlt, ist leer oder enthält nur Leerzeichen | `400` |
| Mitglied existiert nicht | `404` |

Die bisherigen GET-Filter und `PUT /api/expense-shares/{id}/pay` bleiben erhalten.

## Pipeline in MongoDB Compass prüfen

In **Roomies → expenseShare → Aggregations** folgende Pipeline verwenden.
Den Platzhalter durch eine echte Member-ID ersetzen. Das Referenzfeld `memberId`
enthält einen String, kein ObjectId-Objekt.

```json
[
  {
    "$match": {
      "memberId": "<Member-ID>",
      "status": { "$in": ["OPEN", "PAID"] }
    }
  },
  {
    "$group": {
      "_id": "$status",
      "count": { "$sum": 1 },
      "totalAmount": { "$sum": "$amountShare" }
    }
  }
]
```

- `$match` begrenzt die Eingabe auf das angefragte Mitglied und die erlaubten Statuswerte.
- `$group` fasst nach Zahlungsstatus zusammen.
- `$sum: 1` zählt die Anteile pro Gruppe.
- `$sum: "$amountShare"` addiert die zugehörigen Beträge.
- Compass verwendet `_id` für den Gruppenschlüssel; die API bildet ihn auf `id` ab.
- Java bildet `count` als `Long` und `totalAmount` als `Double` ab.

Zum Gegenprüfen in **Documents** nach `memberId` und dem jeweiligen `status`
filtern, Dokumente zählen und ihre `amountShare`-Werte addieren. Andere Mitglieder
dürfen nicht mitgezählt werden. Die reine Pipeline liefert auch bei unbekannten
IDs keine Ergebnisse; der Service prüft vorher die Member-Existenz und liefert
über den REST-Endpunkt dann `404`.

Die Beträge bleiben gemäss Projektentscheidung `Double`. Bei Summen können kleine
binäre Rundungsabweichungen auftreten. Beim Vergleich von CHF-Beträgen mit zwei
Nachkommastellen auf ganze Rappen vergleichen oder eine kleine numerische Toleranz
verwenden. Die Aggregation verändert oder rundet die gespeicherten Anteile nicht.
