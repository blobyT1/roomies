# ExpenseShares: Aufteilung und lokale API-Prüfung

`Expense` enthält weiterhin den ursprünglichen Betrag und `createdByMemberId`.
`memberIds` gehört ausschliesslich zum Create-DTO. Eine Aufteilung erstellt einen
`ExpenseShare` pro ausgewähltem Mitglied; andere WG-Mitglieder werden nicht einbezogen.
Auch das erfassende Mitglied darf von der Aufteilung ausgeschlossen werden.

## Expense mit Aufteilung erstellen

In Postman: `POST http://localhost:8080/api/expenses`, Body → raw → JSON:

```json
{
  "title": "Gemeinsamer Einkauf",
  "amount": 60.00,
  "date": "2026-11-13",
  "createdByMemberId": "<Erfasser-ID>",
  "memberIds": ["<Mitglied-A-ID>", "<Mitglied-B-ID>"]
}
```

Erwartet: `201` mit dem bisherigen Expense-Antwortformat und genau zwei offene
Shares über CHF 30.00. Beide ausgewählten Mitglieder müssen existieren und zur WG
des erfassenden Mitglieds gehören. `deadline` und `notes` bleiben optional.

Ohne `memberIds` oder mit `memberIds: null` wird wie bisher nur der Expense erstellt.
Ein explizites `memberIds: []`, leere IDs oder doppelte IDs ergeben `400`.
Mitglieder einer anderen WG ergeben ebenfalls `400`; nicht gefundene Mitglieder `404`.
Alle Eingaben und ausgewählten Mitglieder werden vor dem Speichern geprüft.

## Rappen und Restbeträge

- Gespeicherte Beträge verwenden `Double`; die Verteilung rechnet intern mit `long`-Rappen.
- Bei einer Aufteilung muss der Gesamtbetrag ganze Rappen darstellen. Zum Beispiel
  wird CHF 2.335 mit `400` abgelehnt, statt den ursprünglichen Betrag zu verändern.
  Ohne Aufteilung bleibt die bisherige Validierung erhalten: endlich und grösser als null.
- Jeder Anteil erhält zunächst den ganzzahligen Grundbetrag. Übrige Rappen gehen
  der Reihe nach an die ersten IDs in `memberIds`.
- CHF 100 auf drei Personen ergibt deshalb CHF 33.34, CHF 33.33 und CHF 33.33.
- Die Summe stimmt in Rappen exakt. Binäre `Double`-Summen sind kein geeigneter
  Vergleich für Geldgleichheit. Technisch nicht darstellbare Beträge werden beim Split abgelehnt.
- Gibt es weniger Rappen als ausgewählte Mitglieder, können einzelne Anteile CHF 0.00
  betragen; trotzdem erhält jedes ausgewählte Mitglied genau einen Share.

## Shares lesen und Zahlung bestätigen

| Request | Ergebnis |
| --- | --- |
| `GET /api/expense-shares` | Alle Shares, `200` |
| `GET /api/expense-shares?expenseId=<ID>` | Shares eines Expense |
| `GET /api/expense-shares?memberId=<ID>` | Shares eines Mitglieds |
| `GET /api/expense-shares?expenseId=<ID>&memberId=<ID>` | Beide Filter kombiniert |
| `GET /api/expense-shares/<Share-ID>` | `200`, sonst `404` |

Listen ohne Treffer liefern `200` und `[]`.

`PUT http://localhost:8080/api/expense-shares/<Share-ID>/pay`, Body → raw → JSON:

```json
{
  "memberId": "<Mitglied-ID dieses Shares>"
}
```

Nur `OPEN → PAID` ist erlaubt. Erfolgreiche Bestätigung liefert `200` und setzt
`paidAt`. Fehlende oder falsche Member-ID sowie erneute Bestätigung ergeben `400`;
ein fehlender Share ergibt `404`. Abgelehnte Aktionen ändern den Share nicht und
rufen kein `save()` auf. Es gibt keinen POST-Endpunkt zum Erstellen beliebiger Shares.

## Aktuelle Grenzen

- Diese Endpunkte sind für lokale Entwicklung vorgesehen. Die übergebene
  `memberId` ist noch keine authentifizierte Identität.
- Expense und Shares werden ohne gemeinsame MongoDB-Transaktion gespeichert.
  Bei einem Datenbankfehler während des Speicherns können ein Expense ohne alle
  Shares oder nur ein Teil der Shares bestehen bleiben. Ein erneuter POST ist
  keine automatische Reparatur und kann einen weiteren Expense erzeugen.
- Auch die Prüfung und Speicherung der Zahlungsbestätigung ist noch kein atomarer
  Vergleich mit dem vorherigen Status. Gleichzeitige Bestätigungen sind nicht abgesichert.
- Zahlungsbestätigung dokumentiert einen Status; es findet keine Finanztransaktion statt.
