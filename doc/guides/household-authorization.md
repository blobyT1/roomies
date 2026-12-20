# WG-Berechtigungen in REAL

Der Backend-Prozess auf Port 8081 verwendet die verifizierte `sub` des Auth0-Tokens.
`HouseholdAccessService` ordnet sie über `Member.auth0UserId` der Mitgliedschaft
in der angefragten WG zu. Die Rolle stammt aus dieser Mitgliedschaft. Ein Konto
kann in mehreren WGs Mitglied sein und in jeder eine andere Rolle haben.

| Aktion in REAL | MEMBER | ADMIN derselben WG |
| --- | --- | --- |
| WG, Members, Chores, Rotationen, Shopping und Ausgaben der eigenen WG sehen | Ja | Ja |
| Chores und Rotationen erstellen, Chores an Members derselben WG zuweisen | Ja | Ja |
| Einkäufe erstellen und als gekauft markieren | Ja | Ja |
| Eigene zugewiesene Chores abschliessen und eigene Ausgabenanteile bezahlen | Ja | Ja |
| Ausgaben für die eigene Member-ID erfassen und mit Members derselben WG teilen | Ja | Ja |
| Einladungscode der eigenen WG ersetzen | Nein | Ja |
| Aktive MEMBER derselben WG [deaktivieren](member-deactivation.md) | Nein | Ja |

WG-Gründung und Beitritt laufen über die Onboarding-API. Die bisherigen
`POST /api/households` und `POST /api/members` sind in REAL auch für ADMIN gesperrt.
Spring Security lässt die vorhandenen, einzeln freigegebenen Methoden und Pfade
durch. Weitere Routen wie `/testmongodb` bleiben in REAL gesperrt.

## Datenumfang

- Ungefilterte Listen für Haushalte, Members, Chores, Einkäufe, Ausgaben und
  Ausgabenanteile liefern nur Datensätze aus WGs mit aktiver Mitgliedschaft. Ohne aktive Mitgliedschaft
  liefern diese Listen `[]`. Vorhandene Filter gelten innerhalb dieser Auswahl.
- Chore-Rotationen und die Chore-Statusaggregation erwarten weiterhin
  `householdId`. Bei einem Abruf per Ressourcen-ID prüft das Backend die
  Zugehörigkeit des gespeicherten Datensatzes.
- Für Ausgaben bestimmt der gespeicherte Ersteller die WG. Ein Ausgabenanteil
  ist nur gültig, wenn sein Member und die referenzierte Ausgabe zur selben
  WG gehören. Die Zahlungsaggregation übernimmt diese Einschränkung vor dem
  Zählen und Summieren.
- Im regulären Betrieb wird bei Abschluss, Zahlung und Ausgabenerstellung die übergebene Member-ID
  mit der eigenen Mitgliedschaft in genau dieser WG abgeglichen. Auch ein
  ADMIN kann fremde Aufgaben oder Ausgabenanteile nicht in fremdem Namen erledigen.

## Mit Postman prüfen

In REAL `http://localhost:8081` und einen Auth0-Bearer-Token der Roomies API
verwenden. `GET /api/onboarding/memberships` liefert die passenden
`householdId`- und `memberId`-Werte für dieses Konto.

| Beispiel | Erwartet |
| --- | --- |
| `GET /api/households` ohne Token | 401 |
| `GET /api/households` mit gültigem Token | 200, nur eigene WGs |
| `GET /api/members?householdId=FREMDE_WG` | 403 |
| `PUT /api/chores/CHORE_ID/complete?memberId=EIGENE_MEMBER_ID` | 200 bei eigener zugewiesener Chore |
| Derselbe PUT mit der Member-ID einer anderen Person | 403 |
| `PUT /api/expense-shares/SHARE_ID/pay` mit `{"memberId":"EIGENE_MEMBER_ID"}` | 200 bei eigenem offenem Anteil |
| `POST /api/onboarding/households/WG_ID/join-code/rotate` als MEMBER | 403 |

Fehlende Ressourcen können 404 liefern. Die Demo auf Port 8080 verwendet
weiterhin `ROOMIES_DEMO_SUB` und die manuelle Member-Auswahl. In REAL sollte
das Frontend die eigene Member-ID pro WG aus dem Onboarding abrufen, um
Abschluss, Zahlung und Ausgabenerstellung mit der richtigen ID zu senden.

## Super-Admin in REAL

Setze `ROOMIES_SUPER_ADMIN_SUB` in `.env.real` oder in der Konfiguration der REAL-Instanz auf die vollständige Auth0-User-ID des freigegebenen Kontos. Mit leerer Variable ist der Modus deaktiviert. Nach einem Neustart erscheint **Super-Admin** in der Navigation des freigegebenen Kontos, auch wenn es selbst noch keiner WG angehört.

Die Ansicht zeigt alle Haushalte und die Mitglieder der gewählten WG. Mit **Als … öffnen** wechselst du in die WG-Ansicht eines aktiven Mitglieds. Dort nutzt du Chores, Shopping, Finanzen, Roomie Score und die übrigen WG-Ansichten im Kontext dieser Person. Onboarding, Join Codes und Deaktivierung bleiben an die reguläre Mitgliedschaft des angemeldeten Kontos gebunden. Mit **Modus beenden** kehrst du zu deinen eigenen Mitgliedschaften zurück.

REAL prüft die Freigabe anhand der verifizierten `sub` bei jeder Anfrage im Modus. Die bestehende WG- und Eigentumsprüfung gilt für das ausgewählte aktive Mitglied. Formulare aus einer früheren Auswahl müssen nach einem Wechsel erneut geladen werden. Einträge mit `Super-admin request` im Backend-Anwendungslog enthalten die Auth0-ID des Admin-Kontos, die ausgewählte Member- und WG-ID, Methode, Pfad und HTTP-Status. Die Aufbewahrung richtet sich nach der Konfiguration der Anwendungslogs.

### Mit Postman prüfen

Verwende den Bearer-Token des freigegebenen Auth0-Kontos und das REAL-Backend auf Port 8081.

| Anfrage | Erwartet |
| --- | --- |
| `GET /api/super-admin/households` | Alle Haushalte |
| `GET /api/super-admin/households/WG_ID/members` | Aktive und inaktive Mitglieder dieser WG |
| `GET /api/onboarding/memberships` mit `X-Roomies-Acting-Member: MEMBER_ID` | Die ausgewählte aktive Mitgliedschaft |
| `GET /api/households/WG_ID` mit demselben Header | Die WG des ausgewählten Mitglieds |
| Derselbe Abruf für eine andere WG oder mit einem inaktiven Mitglied | 403 |
| Verzeichnis oder Acting-Header mit einem gewöhnlichen REAL-Token | 403 |

[Spring Security zur Autorisierung von HTTP-Routen](https://docs.spring.io/spring-security/reference/7.1/servlet/authorization/authorize-http-requests.html)
