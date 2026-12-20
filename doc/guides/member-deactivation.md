# Mitglieder in REAL deaktivieren

Die Deaktivierung betrifft einen Member-Datensatz einer bestimmten WG. Das
Backend ermittelt die ADMIN-Mitgliedschaft dieser WG über die verifizierte
`sub` des Auth0-Tokens. Es setzt `status` auf `INACTIVE` und speichert die
Austrittszeit in `leftAt` (Europe/Zurich). Alte Member-Dokumente ohne `status`
gelten als `ACTIVE`.

## Mit Postman prüfen

1. In REAL mit dem Bearer-Token eines aktiven ADMIN `GET http://localhost:8081/api/members?householdId=WG_ID`
   senden. Die `id` eines Eintrags mit `role: MEMBER` und `status: ACTIVE`
   kopieren. In MongoDB Compass entspricht sie dem Feld `_id` in `RoomiesReal.member`.
2. `PUT http://localhost:8081/api/members/MEMBER_ID/deactivate` mit demselben
   Token und leerem Body senden. Erwartet wird `204 No Content`.
3. Die Member-Liste mit dem ADMIN-Token erneut abrufen. Derselbe Eintrag zeigt
   `status: INACTIVE` und `leftAt`. In Compass können die Chores der WG anhand
   von `householdId` in `RoomiesReal.chore` geprüft werden. Eine einmalige,
   zugewiesene Chore steht danach auf `OPEN`. Bei der laufenden Rotationsaufgabe
   bleibt `_id` gleich und `assignedMemberId` wechselt zum nächsten aktiven
   Mitglied. Die zugehörige Definition steht in `RoomiesReal.choreRotation`.
4. Mit dem Token des deaktivierten Members `GET /api/onboarding/memberships`
   abrufen. Die betroffene WG fehlt. Ein direkter Zugriff auf diese WG führt
   zu `403`. Andere aktive Mitgliedschaften sind weiterhin verfügbar.

| Fall | Ergebnis |
| --- | --- |
| Token fehlt oder ist ungültig | `401 Unauthorized` |
| Aufrufer ohne aktive ADMIN-Rolle dieser WG, Ziel mit ADMIN-Rolle oder Zugriff in DEMO | `403 Forbidden` |
| Member-ID existiert nicht | `404 Not Found` |
| Member bereits deaktiviert, Aufrufer ist berechtigt | `409 Conflict` |

## Auswirkungen auf Aufgaben und Ausgaben

- Eine einmalige, noch zugewiesene Chore wird wieder `OPEN`. Die Zuweisung
  entfällt. ID, Titel, Punkte, Frist und Notizen bleiben erhalten.
- Bei einer laufenden Rotation übernimmt das nächste aktive Mitglied in der
  gespeicherten Reihenfolge dieselbe Aufgabe mit derselben Frist. Ohne aktiven
  Nachfolger pausiert der Plan und die Aufgabe bleibt `OPEN` ohne Zuweisung.
  Laufende Rotationsaufgaben werden in REAL über den Plan zugewiesen.
- Aktive Mitglieder der WG sehen historische Chores, Ausgaben, Anteile und
  Namen weiterhin. Auch offene Ausgabenanteile behalten ihren ursprünglichen
  Betrag, Status und Member-Bezug. Eine Zahlung über die deaktivierte
  Mitgliedschaft ist gesperrt.
- Neue Zuweisungen und Ausgabenaufteilungen erfordern aktive Mitglieder.
  Ein erneuter Beitritt zur gleichen WG per Einladungscode liefert `409`.
  Eine Reaktivierung oder Wiederaufnahme pausierter Pläne ist ausserhalb
  dieses Funktionsumfangs.

Deaktivierung und Korrekturen an den Chores werden in derselben
MongoDB-Transaktion gespeichert. Die Rotation behält ihre Versionsprüfung und
ihr festes Wochentagsraster. Der Scheduler prüft die Mitgliedschaften ohne
HTTP-Anfrage oder Token.
