# Backend-Authentifizierung mit Auth0

Das Backend ist ein zustandsloser OAuth2 Resource Server. Die bestehenden
REST-Endpunkte unter `/api/**` erfordern einen gültigen Auth0-Access-Token im
HTTP-Header. Auch der bestehende Diagnose-Endpunkt `/testmongodb` ist geschützt.
Die URLs, Request-Bodies, DAOs und fachlichen Prüfungen bleiben unverändert.

## Konfiguration

Diese Umgebungsvariablen vor dem Backend-Start setzen:

```dotenv
MONGODB_URI=deine-bisherige-mongodb-verbindungszeichenfolge
AUTH0_DOMAIN=dein-tatsaechlicher-tenant.eu.auth0.com
AUTH0_AUDIENCE=https://api.roomies.example
ROOMIES_DEMO_SUB=auth0|replace-with-your-user-id
```

`.env.example` enthält ausschliesslich Platzhalter. Die echte `.env` bleibt
ignoriert und wird nicht überschrieben. Die Startkonfiguration lädt die gemeinsame
`.env` zusammen mit `.env.demo` oder `.env.real` für Modus, Datenbank und Port.
Java lädt `.env` nicht automatisch; die VS-Code-Konfiguration setzt `envFile`
explizit, die JAR-Variante verwendet einen Spring-Konfigurationsimport.
Für die Authentifizierung ist kein Auth0-Client-Secret im Backend
nötig. Fehlende Konfiguration wird nicht durch einen ungeschützten Modus ersetzt.

`AUTH0_DOMAIN` ist nur der Hostname des tatsächlichen Auth0-Tenants, ohne
`https://`, Pfad oder abschliessenden Slash. Daraus entstehen:

```text
Issuer:   https://<AUTH0_DOMAIN>/
JWKS:     https://<AUTH0_DOMAIN>/.well-known/jwks.json
Audience: https://api.roomies.example
```

Der Issuer muss exakt mit `iss` des vom tatsächlichen Tenant ausgestellten
Access-Tokens übereinstimmen, einschliesslich des abschliessenden Slashs. Bei
einer Auth0 Custom Domain muss die Konfiguration zur tatsächlich verwendeten
Token-Ausstellerdomain passen. Die Audience ist die Kennung der **Roomies API**,
nicht die Auth0-Client-ID und nicht die lokale Backend-URL.

## Sicherheitsverhalten

`SecurityConfiguration` konfiguriert eine zentrale `SecurityFilterChain`:

- Alle bestehenden Controller benötigen Authentifizierung. In DEMO muss die
  verifizierte Auth0-`sub` zusätzlich `ROOMIES_DEMO_SUB` entsprechen. In REAL
  stehen Onboarding und freigegebene WG-Endpunkte zur Verfügung. Die
  WG-Endpunkte prüfen zusätzlich die Mitgliedschaft und, bei eigenen Aktionen,
  die Member-ID des angemeldeten Benutzers.
- Fehlender, ungültiger oder nicht vertrauenswürdiger Bearer-Token ergibt HTTP 401.
- Ein gültiger Token einer anderen Identität ergibt in DEMO HTTP 403.
- Keine Form- oder Basic-Anmeldung und keine eigene Passwortverwaltung.
- `SessionCreationPolicy.STATELESS`: Jeder API-Aufruf benötigt seinen Token;
  eine erfolgreiche Anfrage erzeugt keine Login-Session für spätere Aufrufe.
- CSRF wird für `/api/**` ausgenommen, da die API den Bearer-Header verwendet.
  Die übrige CSRF-Konfiguration und die Standard-Sicherheitsheader bleiben aktiv.
  Der Standard-Resource-Server nimmt zusätzlich Bearer-Anfragen von CSRF aus.
- Interne ERROR-Dispatches dürfen vorhandene MVC-Fehlerantworten ausgeben;
  direkte Anfragen werden weiterhin authentifiziert.

Spring Boots Standard-JWT-Decoder übernimmt die Signaturprüfung mit den öffentlichen
Schlüsseln aus Auth0s JWKS. In `application.properties` werden der Issuer, die
Audience und ausschliesslich **RS256** konfiguriert. Die Standardvalidatoren prüfen
auch `exp` und `nbf`, mit Springs üblicher Uhrentoleranz von 60 Sekunden.
Eine Audience-Liste ist zulässig, wenn sie `https://api.roomies.example` enthält.

Durch die explizite JWKS-Adresse ist keine OIDC-Discovery beim Anwendungsstart
nötig. Die Schlüssel werden durch die Standardinfrastruktur geladen und gecacht;
für neue beziehungsweise noch nicht gecachte Schlüssel muss Auth0 erreichbar sein.

Der ChoreRotation-Scheduler arbeitet intern mit Services und Repositories und
benötigt keinen HTTP-Token. Seine Termin- und Zustandslogik bleibt unverändert.

## Verifizierte Identität im WG-Zugriff

Nach erfolgreicher Prüfung steht der `Jwt` als Principal im Spring SecurityContext
bereit. Der Onboarding-Controller erhält ihn über `@AuthenticationPrincipal`.
Im regulären REAL-Betrieb ordnet der `HouseholdAccessService` die verifizierte
`sub` einer aktiven Mitgliedschaft in der angefragten WG zu. Die Rolle für
WG-Aktionen stammt aus dieser Mitgliedschaft. Der JWT stellt folgende Werte bereit:

```java
jwt.getSubject();  // sub: Auth0-Identität
jwt.getIssuer();   // iss: verifizierter Aussteller
jwt.getAudience(); // aud: verifizierte Zielgruppe
```

`Authentication.getName()` liefert standardmässig den Subject-Wert. Dafür wird
kein öffentlicher Identitäts-Endpunkt eingeführt. Der automatisierte Test verwendet
einen ausschliesslich in den Testquellen vorhandenen Beispielcontroller.

## Mit Postman prüfen

1. Das Backend mit den konfigurierten Umgebungsvariablen starten.
2. `GET http://localhost:8080/api/households` mit **Authorization → No Auth**
   senden: Erwartet wird **401 Unauthorized**.
3. Einen echten Auth0-**Access-Token für die Roomies API** besorgen. Bei der
   Autorisierung muss `audience=https://api.roomies.example` angefordert werden.
   Einen ID-Token oder ein beliebiges JWT aus einem Online-Generator nicht verwenden.
4. In Postman **Authorization → Bearer Token** auswählen und nur den Access-Token
   einfügen. Postman setzt daraus den Header:

   ```http
   Authorization: Bearer <ACCESS_TOKEN>
   ```

5. Dieselbe GET-Anfrage erneut senden: Mit gültigem Token, in DEMO passender `sub` und erreichbarer MongoDB
   wird die bisherige Haushaltsliste mit HTTP **200** geliefert.
6. Einen veränderten oder ausreichend lange abgelaufenen Token einsetzen:
   Erwartet wird **401**. Die Standard-Uhrentoleranz beim Ablauf berücksichtigen.
7. Mit gültigem Token einen bestehenden POST- oder PUT-Endpunkt prüfen, z. B.:

   ```http
   PUT http://localhost:8080/api/chores/CHORE_ID/complete?memberId=ASSIGNED_MEMBER_ID
   Authorization: Bearer <ACCESS_TOKEN>
   ```

   `CHORE_ID` stammt aus `_id` des ausgewählten Dokuments in **`chore`**;
   `ASSIGNED_MEMBER_ID` aus `assignedMemberId` **desselben Dokuments**. Kein Body.
   Die bisherige fachliche Validierung entscheidet weiterhin über 200, 400 oder 404.

Wer den Token direkt mit Postman holen möchte, kann **OAuth 2.0 → Authorization
Code (With PKCE)** verwenden: Authorization URL `https://<AUTH0_DOMAIN>/authorize`,
Access Token URL `https://<AUTH0_DOMAIN>/oauth/token`, Client-ID der vorhandenen
Auth0-Anwendung, PKCE-Methode **S256**, Scope z. B. `openid profile email` und
zusätzlicher Authorize-Parameter `audience=https://api.roomies.example`.
Die von Postman angezeigte Callback-URL muss in Auth0 für diese Anwendung erlaubt
sein. Die Client-Authentifizierung richtet sich nach dem Typ der bestehenden
Auth0-Anwendung; etwaige vertrauliche Werte nur lokal in Postman hinterlegen.
Das Backend erhält weder Authorization Code noch Client-Secret, sondern den
fertigen Access-Token.

## Automatisierte Prüfung

Neu ist `SecurityConfigurationTests` als MVC-Slice mit echten Spring-Security-Filtern
und dem automatisch konfigurierten JWT-Decoder. Die Tests erzeugen RSA-Testschlüssel
nur im Speicher und stellen ausschliesslich den öffentlichen Schlüssel über einen
lokalen JWKS-Testserver auf einem zufälligen Loopback-Port bereit. Datenzugriffe
werden gemockt; echte Auth0-Zugangsdaten und eine Atlas-Verbindung sind nicht nötig.

Geprüft werden insbesondere:

- 401 für ungeschützte Aufrufe aller bestehenden API-Bereiche und Schreibmethoden.
- Ungültige, abgelaufene, noch nicht gültige und unsignierte Tokens.
- Falscher Issuer, falsche/fehlende Audience, falsche Signatur und RS512 statt RS256.
- Erfolgreiche Signatur-/Claim-Prüfung und unveränderte Controller-Antworten
  einschliesslich POST, PUT, Aggregationen, 400 und 404.
- Zugriff auf die verifizierte Identität, zustandslose Folgeanfragen und erhaltene
  CSRF-Prüfung ausserhalb der API für Anfragen ohne Bearer-Header.

Beispielbefehle mit Java 25:

```powershell
.\mvnw.cmd '-Dmaven.compiler.proc=full' -DskipTests compile
.\mvnw.cmd '-Dmaven.compiler.proc=full' '-Dtest=SecurityConfigurationTests' test
.\mvnw.cmd '-Dmaven.compiler.proc=full' test
```

Falls der vorhandene Windows-Wrapper scheitert, dieselben Argumente mit dem lokal
installierten beziehungsweise gecachten `mvn.cmd` ausführen. Der bestehende
Kontexttest verwendet feste Test-Properties, deaktiviert den Scheduler und
benötigt keine echte Auth0-Konfiguration oder Atlas-Verbindung. Ein MongoDB-Client
kann dabei eine lokale Verbindungswarnung ausgeben; es werden keine Daten abgefragt.

## Nächste Issues und Grenzen

Frontend-Aufrufe ohne gültigen Bearer-Token erhalten **401**. In DEMO erhalten
andere Identitäten trotz gültigem Token **403**. Die Tokenweitergabe und Auswahl
der Zielumgebung werden im separaten Frontend gepflegt. Bei direkten Browseraufrufen auf eine
andere Origin muss zudem eine passende CORS-Konfiguration abgestimmt werden;
dieses Issue fügt keine pauschale Freigabe von Origins hinzu.

Die Onboarding-API speichert die verifizierte `sub` in neuen Member-Dokumenten.
Die REAL-Endpunkte prüfen darüber die WG-Zugehörigkeit und die nötigen Rechte.
Clientseitige Member-IDs für Aktionen im eigenen Namen werden in REAL gegen diese
Mitgliedschaft abgeglichen. Die Demo behält die manuelle Member-Auswahl.
[WG-Berechtigungen](household-authorization.md)

Die automatisierten Tests verwenden echte lokale Signaturen, aber keinen echten
Auth0-Tenant. Ein tatsächlicher Auth0-/Postman-End-to-End-Test bleibt manuell.

Startkonfiguration und die private DEMO-Regel stehen in
[DEMO und REAL getrennt betreiben](demo-real-environments.md).

## Technische Referenzen

- [Spring Boot 4.1: OAuth2 Resource Server](https://docs.spring.io/spring-boot/4.1/reference/security/oauth2.html)
- [Spring Security 7.1: JWT-Prüfung und Konfiguration](https://docs.spring.io/spring-security/reference/7.1/servlet/oauth2/resource-server/jwt.html)
- [Auth0: JWKS-Endpunkt](https://support.auth0.com/center/s/article/Difference-between-JWK-and-PEM)
