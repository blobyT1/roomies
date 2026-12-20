# Roomies

![Tests](.github/badges/tests.svg)
![Coverage](.github/badges/jacoco.svg)
![Branches](.github/badges/branches.svg)

Roomies ist eine Web-Applikation, mit der Wohngemeinschaften ihre Aufgaben, Einkäufe und gemeinsamen Ausgaben organisieren. Der Roomie Score macht sichtbar, wofür Mitglieder Punkte gesammelt haben. Der KI-Assistent beantwortet Fragen zu WG-Daten und hilft beim Erstellen einzelner Einträge.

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
  - [Frontend](#frontend)
  - [KI-Funktionen](#ki-funktionen)
  - [Optionale Anforderungen](#optionale-anforderungen)
- [Fazit](#fazit)
  - [Stand der Implementation](#stand-der-implementation)

# Einleitung

Roomies entstand als Einzelprojekt im Modul Software Engineering 2 an der ZHAW im Herbstsemester 2026. Ausgangspunkt war eine alltägliche Situation in einer WG. Eine Person hat den Wocheneinkauf bezahlt, eine andere hat das Badezimmer noch nicht geputzt, und wer diese Woche den Abfall hinausbringt, steht womöglich nur irgendwo im Gruppenchat. Jede dieser Informationen ist für sich klein. Dass sie an verschiedenen Orten stehen, macht die Abstimmung aufwendig.

In Roomies wählt ein Mitglied seine WG und sieht die eigenen zugewiesenen Aufgaben und offenen Zahlungsanteile sowie die gemeinsame Einkaufsliste. Wiederkehrende Aufgaben lassen sich mit einer Wochenrotation verteilen. Für Ausgaben wählt die erfassende Person aus, wer bei der Aufteilung dabei ist. Der Roomie Score ergänzt diese Organisation um eine persönliche Punkteabrechnung und eine Rangliste je Monat und WG. Punkte entstehen aus konkreten Handlungen wie einem Aufgabenabschluss, einem Einkauf oder einem fristgerecht bezahlten Anteil. Bei Zahlungen zählt die Fristtreue.

Die produktive Anwendung nutzt das REAL-Backend. Ein Auth0-Konto kann eine WG gründen und wird dort Admin-Member. Weitere Personen treten mit einem Join Code bei. Die Anwendung prüft den Zugriff pro WG und ordnet Aktionen dem handelnden Mitglied zu. Das Spring-Boot-Backend und das SvelteKit-Frontend werden in zwei Repositories entwickelt. [Frontend-Repository](https://github.com/blobyT1/roomies-frontend) · [Projektboard](https://github.com/users/blobyT1/projects/4)

## DEMO-Backend

DEMO diente in der frühen Entwicklung als Lab und Testumgebung. Bevor die reguläre Anwendung mit Auth0-verknüpften Mitgliedschaften und WG-bezogener Autorisierung eingerichtet war, konnte ich die grundlegenden Abläufe mit vorhandenen Testhaushalten und Beispielmitgliedern ausprobieren. Die Umgebung blieb für die weitere Entwicklung bestehen. Neue Funktionen und Tests konnten dort zuerst mit Beispieldaten erprobt werden, bevor ich sie im regulären Anwendungskontext geprüft habe.

DEMO verwendet denselben Backend-Code mit einer eigenen Datenbank und einer separaten Zugriffsfreigabe. Das schützt den Datenbestand der produktiven WGs bei Entwicklungs- und Schreibtests. Die folgenden Modelle, Abläufe und Ansichten beschreiben die reguläre Roomies-Anwendung.

Im verwendeten Fern-Workspace steht eine Dokumentationsseite zur Verfügung. Dort wurde ausschliesslich die aus der REAL-Postman-Collection erzeugte API-Dokumentation veröffentlicht. REAL deckt mit **39 Endpunkten** vier mehr ab als DEMO mit **35 Endpunkten**. Für DEMO steht die JSON-Collection zum Import in Postman bereit. [Postman-Collection für DEMO](doc/postman/roomies-demo.postman_collection.json) · [Postman-Anleitung](doc/postman/postman.md)

![Fern meldet beim Veröffentlichen der DEMO-Collection, dass das Limit von einer Dokumentationsseite erreicht ist (1/1).](doc/screenshots/fern-docs-site-limit.png)

# Boards

Die drei Boards folgen den Modulen Explore, Create und Evaluate des Kurs-Playbooks. Sie halten fest, wie aus dem Problem im WG-Alltag die Produktidee und ein Vorschlag zur Evaluation wurden. Aussagen zum Nutzungsverhalten, zum Nutzen und zur Finanzierung sind dort als Hypothesen formuliert, soweit keine Ergebnisse vorliegen.

## Explore-Board

### TRENDS & TECHNOLOGIE

- **Digitale Alltagsorganisation** – Chats, geteilte Listen und mobile Web-Anwendungen sind mögliche Werkzeuge für spontane Absprachen.
- **Gemeinsam genutzte Ressourcen** – Beim Wohnen mit anderen müssen Zeit, Haushaltsarbeit und Kosten koordiniert werden.
- **Automatisierung von Routineaufgaben** – Ein wiederkehrender Plan kann die nächste Zuständigkeit sichtbar machen und erneute Absprachen sparen.
- **Gamification und Personalisierung** – Eigene Ziele und nachvollziehbare Fortschritte können den Einstieg und die regelmässige Nutzung unterstützen.
- **KI-Assistenz in natürlicher Sprache** – Ein kurzer Satz kann ein Formular vorbereiten oder eine Frage beantworten, wenn die Assistenz auf die relevanten WG-Daten zugreifen darf.
- **Cloud und Identitätsdienste** – Eine gemeinsame Datenbasis und ein zentraler Login ermöglichen den Zugriff aus unterschiedlichen Browsern und Geräten.

### POTENTIELLE PARTNER & WETTBEWERB

**Potenzielle Partner und technische Dienste**

| Partner oder Dienst | Relevanz für Roomies |
| --- | --- |
| Studentenwohnheime und Wohnorganisationen | Möglicher Zugang zu WG-Haushalten und Kontaktpersonen für Pilotversuche. |
| Hochschulen und Studierendenorganisationen | Mögliche Kanäle, um Studierende beim Einzug oder beim Semesterstart zu erreichen. |
| Auth0, MongoDB Atlas und Microsoft Azure | Dienste für Anmeldung, gemeinsame Datenspeicherung und den Betrieb der Web-Anwendung. |
| ZHAW-KI-Gateway und Open-Meteo | Dienste für KI-Assistenz und für Wetterinformationen am Haushaltsort. |

**Wettbewerb und Ersatzlösungen**

- **Splitwise** steht für den Teilbereich gemeinsamer Ausgaben. Ein Haushalt kann damit Beträge abgleichen und mit weiteren Werkzeugen Aufgaben und Einkauf organisieren.
- **Messenger und geteilte Notizen** haben eine niedrige Einstiegshürde. Eine Information über eine Zahlung oder eine Aufgabe bleibt dabei oft an eine Nachricht oder Liste gebunden.
- **Tabellen, Trello und Notion** bieten Flexibilität. Eine WG muss ihr Modell für Zuständigkeiten, Zugriffsrechte und Status selbst aufsetzen und pflegen.

### FAKTEN

- Die betrachtete Wohngemeinschaft hat mehrere Mitglieder, gemeinsame Räume und einen gemeinsamen Bedarf an Verbrauchsgütern.
- Derselbe Haushalt kann fixe und wechselnde Aufgaben sowie Ausgaben mit unterschiedlichen Beteiligten haben. Die passenden Personen müssen pro Ausgabe gewählt werden können.
- Ein Einkauf, eine Aufgabe und ein Zahlungsanteil benötigen unterschiedliche Angaben. Ein Einkaufsartikel kann als gekauft markiert werden, eine Aufgabe braucht eine Zuweisung, und ein Zahlungsanteil gehört einer bestimmten Person.
- Roomies ist ein ZHAW-Studienprojekt mit Web-Oberfläche, Login und gemeinsamer Datenhaltung. Die Projektumsetzung ermöglicht es, die Annahmen später an realistischen Abläufen zu prüfen.

### USER

Im Fokus stehen **Studierende und junge Berufstätige in kleineren und mittleren WGs**. Mitglieder haben unterschiedliche Zeitpläne und wechseln sich bei Aufgaben ab. Manche wohnen erst seit Kurzem zusammen, andere haben bereits gemeinsame Regeln. Der Zeitpunkt der Nutzung hängt vom Anlass ab, etwa unmittelbar nach dem Einkauf, beim Bezahlen oder vor einer fälligen Aufgabe.

Ein WG-Mitglied braucht schnelle Alltagsaktionen und einen Überblick über die eigenen Verpflichtungen. Die Person, die eine WG gründet oder verwaltet, braucht zusätzlich eine einfache Möglichkeit, Mitglieder einzuladen und bei einem Wegzug den Zugriff zu beenden. Dieselbe Person kann in verschiedenen WGs unterschiedliche Rollen haben.

### POTENZIALFELDER

- **Haushaltsarbeit** – Einmalige und wiederkehrende Aufgaben, Zuständigkeiten und Fristen.
- **Finanzen** – Gemeinsame Ausgaben, Teilnehmende, einzelne Anteile und offene Verpflichtungen.
- **Einkauf** – Fehlende Artikel festhalten, parallel planen und doppelte Einkäufe vermeiden.
- **Zusammenarbeit** – Beiträge sichtbar machen, beim Einzug rasch starten und bei personellen Änderungen den Überblick behalten.
- **Assistenz** – Fragen zu vorhandenen Daten beantworten und die Eingabe wiederkehrender Angaben erleichtern.

### ERKENNTNISSE

Die folgenden Erkenntnisse sind Arbeitshypothesen aus der Auseinandersetzung mit typischen WG-Situationen. Ihre Gültigkeit für verschiedene WGs lässt sich durch Beobachtung und Nutzerfeedback prüfen.

- Die Frage «Wer macht das?» entsteht besonders dann, wenn Auftrag, verantwortliche Person und Termin an verschiedenen Orten stehen. Eine Aufgabe mit Frist und Status bündelt diese Informationen.
- Eine gemeinsame Einkaufsliste hat vor allem dann einen Nutzen, wenn sie den aktuellen Stand zeigt. Der Wechsel von offen zu gekauft muss direkt beim Einkauf möglich sein.
- Finanzielle Beiträge und geleistete Haushaltsarbeit sind unterschiedliche Dinge. Eine gemeinsame Übersicht sollte die Herkunft von Punkten verständlich machen.
- Ranglisten können motivieren oder Druck erzeugen. Eine persönliche Abrechnung und ein selbst gewähltes Monatsziel geben Mitgliedern eine Möglichkeit, den eigenen Beitrag einzuordnen.

### BEDÜRFNISSE

- Wissen, welche Aufgaben offen sind, wer zuständig ist und bis wann sie erledigt werden sollen.
- Kosten fair und nachvollziehbar unter den tatsächlich beteiligten Personen aufteilen.
- Erkennen, welche eigenen Beträge offen sind und welche Anteile andere bereits bezahlt haben.
- Sehen, was im Haushalt fehlt und was schon gekauft wurde.
- Einen eigenen Beitrag nachvollziehen können und den organisatorischen Aufwand gering halten.
- In eine WG eingeladen werden und nur auf die Daten der eigenen WG zugreifen können.

### TOUCHPOINTS

| Situation | Berührungspunkt mit Roomies |
| --- | --- |
| Einzug oder erster Besuch | Anmeldung, WG gründen oder mit einem Join Code beitreten. |
| Tages- oder Wochenplanung | Dashboard, zugewiesene Aufgaben, Wochenrotation und Wetterhinweis. |
| Einkauf unterwegs | Artikel ergänzen oder als gekauft markieren. |
| Nach einer gemeinsamen Ausgabe | Betrag, Beteiligte und gegebenenfalls eine Frist erfassen. |
| Nach Überweisung eines Anteils | Eigene Zahlung bestätigen und den Status in der Finanzübersicht prüfen. |
| Monatsrückblick und Fragen im Alltag | Punkteabrechnung und Rangliste ansehen oder den WG-Chat öffnen. |

### WIE KÖNNEN WIR?

**Wie können wir WG-Mitgliedern helfen, Aufgaben, Ausgaben und Einkäufe mit wenig Abstimmungsaufwand zu organisieren und Zuständigkeiten sowie Beiträge verständlich zu machen?**

## Create-Board

### IDEEN-BESCHREIBUNG

Roomies verbindet einen Aufgabenplan mit Wochenrotation, eine gemeinsame Einkaufsliste und eine Übersicht über geteilte Kosten in einer Web-Anwendung für WGs. Die persönliche Punkteabrechnung und der KI-Assistent erleichtern den Überblick und die Erfassung neuer Einträge.

### ADRESSIERTE NUTZER

Die erste Version richtet sich an Mitglieder kleinerer und mittlerer WGs. Besonders relevant ist sie für Personen mit unregelmässigen Tagesabläufen, gemeinsamem Einkauf und wechselnden Beteiligten an Ausgaben. Admin-Members sind als zusätzliche Zielgruppe für Gründung, Einladung und Mitgliederverwaltung berücksichtigt.

### ADRESSIERTE BEDÜRFNISSE

Die Idee konzentriert sich auf klare Zuständigkeiten, eine gemeinsame Einkaufsliste und nachvollziehbare Kostenanteile. Das Dashboard beantwortet die Frage nach den eigenen offenen Verpflichtungen. Die persönliche Punkteabrechnung zeigt die Gründe für erhaltene Punkte, und der KI-Assistent vereinfacht das Nachschlagen und Vorbereiten einzelner Einträge.

### PROBLEME

- **Verstreute Informationen** – Einkaufslisten, Aufgaben und gegenseitige Zahlungen stehen an verschiedenen Orten.
- **Unklare Zuständigkeiten** – Bei wiederkehrenden Aufgaben ist häufig offen, wer als Nächstes dran ist.
- **Aufwendige Abrechnung** – Bei gemeinsamen Ausgaben ist die Zusammensetzung eines offenen Betrags ohne Beteiligtenliste schwer nachvollziehbar.

### IDEENPOTENZIAL

Die Bewertung übernimmt die ursprüngliche Einschätzung aus dem Projekt. Sie dient als Entscheidungshilfe für den Prototyp.

| Kriterium | Einschätzung | Begründung |
| --- | --- | --- |
| Mehrwert | **7/10** | Der Nutzen entsteht durch wiederkehrende kleine Vereinfachungen bei Aufgaben, Einkauf und Abrechnung. Er wächst, wenn mehrere Mitglieder mitmachen. |
| Übertragbarkeit | **6/10** | Die Grundidee passt zu vielen WGs und potenziell weiteren geteilten Haushalten. In grösseren Wohnformen ändern sich Rollen, Verbindlichkeiten und der Informationsbedarf. |
| Aufwand der Machbarkeit | **4/10** | Die Kernfunktionen sind mit etablierten Webtechnologien umsetzbar. Den zusätzlichen Aufwand verursachen Autorisierung je WG, konsistente Statuswechsel, die Rotation, KI-Validierung und der Betrieb. Auf dieser Skala steht 1 für leicht umsetzbar. |

### DAS WOW

Der **Roomie Score mit persönlicher Punkteabrechnung** verbindet verschiedene Beiträge aus dem Alltag. Wer etwa die Küche bis zum Fälligkeitstag reinigt, sieht sowohl die Punkte der Aufgabe als auch den Zuverlässigkeitspunkt mit Begründung. Der KI-Assistent ergänzt diesen Nutzen, indem er aus einem Satz einen überprüfbaren Entwurf für eine Aufgabe, einen Einkaufsartikel oder eine Ausgabe vorbereitet.

### HIGH-LEVEL-KONZEPT

**Ein gemeinsam geführtes WG-Bulletinboard.** Auf demselben Board stehen der Putzplan, die Einkaufsliste und das Haushaltsbuch. Die persönliche Sicht zeigt, welche Einträge mich betreffen und welche Beiträge ich im laufenden Monat geleistet habe.

### WERTVERSPRECHEN

Roomies gibt einer WG einen gemeinsamen Ort für Aufgaben, Einkäufe und Ausgaben. Mitglieder können sehen, was als Nächstes zu tun ist und wie sich ein Betrag oder eine Punktzahl zusammensetzt. Das soll Rückfragen sparen und Haushaltsarbeit sichtbarer machen. Ob die WG ihre bisherigen Werkzeuge tatsächlich seltener braucht, ist eine Frage für die Evaluation.

## Evaluate-Board

### KANÄLE

- **Einladung innerhalb einer WG** – Ein Mitglied gründet den Haushalt und gibt den Join Code gezielt an die Mitbewohnenden weiter. Der erste vollständige Test findet so im Haushalt statt.
- **Studierendenorganisationen und Wohnheime** – Eine kurze Einführung zum Semesterstart oder ein QR-Code in der Willkommensmappe wären Ansätze für ein Pilotprojekt.
- **Empfehlungen zwischen WGs** – Bestehende Mitglieder könnten befreundeten Haushalten einen konkreten Ablauf zeigen, beispielsweise die Wochenrotation oder das Teilen eines Einkaufs.

### UNFAIRER VORTEIL

Die Verbindung aus Organisation, Beitragsnachweis und KI-Unterstützung unterscheidet Roomies fachlich von Einzelwerkzeugen. Ein möglicher schwerer kopierbarer Vorteil entsteht erst mit der Nutzung durch eine ganze WG. Abgemachte Rotationen, gemeinsam gepflegte Listen und nachvollziehbare Beitragsverläufe geben dem Haushalt einen Grund, zur Anwendung zurückzukehren. Wie stark dieser Effekt ist, müsste ein Pilotversuch zeigen.

### KPI

| Geplante Messgrösse | Was sie prüfen würde |
| --- | --- |
| Anteil neu gegründeter WGs mit mindestens zwei aktiven Mitgliedern innerhalb von sieben Tagen | Funktionieren Einladung und Start gemeinsam mit anderen? |
| Anteil der WGs mit einer Aktion in der ersten und vierten Nutzungswoche | Bleibt die Anwendung über den Einrichtungszeitpunkt hinaus nützlich? |
| Anteil fristgerecht abgeschlossener Aufgaben mit gültiger Frist | Ist die Verteilung mit sichtbaren Fälligkeiten im Alltag brauchbar? |
| Anteil fristgerecht bestätigter Ausgabenanteile von Ausgaben mit Frist | Werden offene Verpflichtungen entdeckt und in der App nachgeführt? |
| Anteil vollständig erledigter Testabläufe und beobachtete Rückfragen | Finden Testpersonen Anmeldung, WG-Beitritt, Aufgabe, Einkauf und Kostenaufteilung ohne zusätzliche Erklärung? |
| Anteil geprüfter KI-Entwürfe, die übernommen oder angepasst werden | Spart der Entwurf in der konkreten Eingabesituation Arbeit? |

Diese Kennzahlen sind ein Vorschlag für eine Evaluation. Ein Testablauf könnte zwei Mitglieder einer eigens eingerichteten WG vom Beitritt bis zum Abschluss eines geteilten Einkaufs begleiten. Neben den Zeiten und Abbrüchen wäre zu erfassen, ob beide Personen die Zuständigkeit, den offenen Anteil und die Herkunft der Punkte korrekt erklären können. Die technischen Tests prüfen die Abläufe. Wie gut die Anwendung im WG-Alltag angenommen wird, müsste ein Pilotversuch zeigen.

### EINNAHMEQUELLEN

Im Pitch war eine **Lizenz für Studentenwohnheime oder Studierendenorganisationen** vorgesehen. Eine Organisation könnte den Dienst für mehrere Haushalte finanzieren und ihren Bewohnenden zur Verfügung stellen. Die Eignung dieses Modells hängt unter anderem davon ab, ob Wohnorganisationen ein Bedürfnis nach einem solchen Zusatzangebot haben und wie viel Betriebs- und Supportaufwand entsteht.

Eine im früheren Board beschriebene Alternative wäre eine kostenlose Basisversion mit kostenpflichtigen Erweiterungen für vertiefte Auswertungen oder zusätzliche Assistenz. Beide Modelle sind Hypothesen zur Finanzierung. Der Prototyp dient der Erprobung der Funktionen. Zahlungsbereitschaft und Preis wären Gegenstand einer späteren Evaluation.

## Diskussion Feedback Pitch

Beim Pitch zu Beginn des Semesters stellte ich Roomies anhand einer WG-Situation mit Putzaufgabe, gemeinsamem Einkauf und Rückfragen an der Präsi vor. Die Idee verband Aufgabenrotation, Einkauf und Finanzen mit dem Roomie Score. Damals hatte ich ausserdem ein KI-gestütztes Setup für eine ganze WG und eine Lizenz für Wohnorganisationen vorgesehen. Die ausgewählten Rückmeldungen stammen aus dem Moodle-Forum zum Pitch.

> «Denkst du nicht, dass die Motivation nach ein paar Wochen wieder nachlässt?»

Das kann passieren. Darum ist der Nutzen für mich vor allem im WG-Alltag wichtig. Die Rotation zeigt, wer als Nächstes dran ist, und im Dashboard sind eigene offene Aufgaben und Zahlungsanteile sichtbar. Mit einem selbst gewählten Monatsziel können Mitglieder ausserdem ihren eigenen Fortschritt verfolgen. Ob sie Roomies nach mehreren Wochen regelmässig verwenden, müsste ein Pilotversuch mit WGs zeigen.

> «Wer vergibt die Punkte für den Roomie-Score damit es fair bleibt?»

Das Backend berechnet die Punkte automatisch aus den erfassten Handlungen. Beim Anlegen einer Aufgabe oder eines Einkaufsartikels wählt ein Mitglied einen Punktewert aus den vorgegebenen Stufen. Wer beispielsweise eine Aufgabe mit fünf Punkten bis zum Fälligkeitstag abschliesst, erhält fünf Chore Points und einen Reliability Point. Die persönliche Abrechnung zeigt beide Buchungen mit ihrer Begründung. So lässt sich die Berechnung nachvollziehen. Wie aufwendig eine Aufgabe ist und welcher Wert dafür angemessen ist, muss die WG gemeinsam einschätzen.

> «Was koordiniert die KI alles in der WG? (Ausgaben, Aufgaben etc.)»

Beim Pitch war die Einrichtung einer ganzen WG aus einem Prompt die Idee. In der heutigen Anwendung beantwortet der KI-Chat Fragen zu Aufgaben, Einkäufen und Ausgaben der ausgewählten WG. Er kann auch jeweils einen Entwurf für eine Aufgabe, einen Einkaufsartikel oder eine Ausgabe vorbereiten. Ein Mitglied prüft und bearbeitet den Vorschlag und bestätigt ihn vor dem Speichern. Die Wochenrotation und die Aufteilung von Ausgaben erfolgen nach den festen Regeln von Roomies. Die WG selbst wird über das reguläre Onboarding gegründet.

# Anforderungen

## Use-Case Diagramm

![Use-Case-Diagramm von Roomies](doc/diagrams/neu_use-case.drawio.svg)

Das Diagramm zeigt die aus Sicht der Akteure relevanten Ziele. Der Zugang umfasst Registrierung, Anmeldung und den Einstieg in eine WG. Im WG-Alltag kann ein Mitglied Aufgaben und Wochenrotationen organisieren, Einkäufe pflegen, Ausgaben erfassen und die eigenen Anteile bestätigen. Der Roomie Score, Wetter und KI-Assistenz ergänzen diese Abläufe.

| Akteur | Aufgabe und Berechtigung |
| --- | --- |
| **Member** | Nutzt die Funktionen der aktiven WG, kann Aufgaben erstellen und zuweisen und schliesst eigene Aufgaben sowie eigene Zahlungsanteile ab. |
| **Admin-Member** | Erbt die Mitgliederfunktionen. Kann in der eigenen WG Join Codes erneuern und aktive Mitglieder mit der Rolle `MEMBER` deaktivieren. |
| **Super-Admin** | Kann das globale WG- und Mitgliederverzeichnis öffnen und fachliche Ansichten im Kontext eines ausgewählten aktiven Mitglieds nutzen. Verwaltungsaktionen wie das Erneuern eines Join Codes setzen weiterhin eine eigene Admin-Mitgliedschaft in der betroffenen WG voraus. |
| **AI-Chat** | Externer KI-Dienst für Antworten auf WG-Fragen und strukturierte Entwürfe. |
| **Open-Meteo API** | Externe Quelle für Ortsauflösung und Wettervorhersage. |

Die Vererbung im Diagramm ordnet die Benutzerfunktionen ein. Die konkrete Berechtigung ergibt sich aus dem angemeldeten Konto, der betroffenen WG und der Aktion. Fester Bestandteil der Eigenzuständigkeit ist der Zahlungsanteil. Die Zahlung wird durch das diesem Anteil zugeordnete, handelnde Mitglied bestätigt. [WG-Berechtigungen](doc/guides/household-authorization.md) · [Onboarding und Join Codes](doc/guides/household-onboarding.md)

## Fachliches Datenmodell

![Fachliches ER-Modell mit Zustandsdiagrammen](doc/diagrams/neu_er-modell.drawio.svg)

Das Modell verwendet Chen-Notation. Rechtecke stehen für Entitäten, Ellipsen für fachliche Attribute und Rauten für benannte Beziehungen. Die Kardinalitäten zeigen beispielsweise, dass eine WG mehrere Mitgliedschaften haben kann und jede Mitgliedschaft genau einer WG zugeordnet ist. Technische Referenzen des MongoDB-Modells sind durch die Beziehungen sichtbar.

| Entität | Fachliche Verantwortung |
| --- | --- |
| **Household** | WG mit Name, Adresse, Ort und der Möglichkeit, über einen gültigen Join Code beizutreten. Der Ort ist auch der Bezug für das Wetter. |
| **Member** | Mitgliedschaft eines Kontos in genau einer WG. Sie enthält Anzeigename, E-Mail, WG-Rolle und Mitgliedsstatus. Ein Konto kann Mitgliedschaften in mehreren WGs haben. |
| **Chore** | Aufgabe mit Titel, Punkten und Fälligkeit. Sie kann einem Mitglied zugewiesen sein, einmalig entstehen oder aus einem Wochenplan stammen. Beim Abschluss wird der Zeitpunkt festgehalten. |
| **ChoreRotation** | Plan für einen Wochentag mit geordneter Mitgliederauswahl und nächster Fälligkeit. Er erzeugt einzelne Aufgaben und kann auf das aktuelle Vorkommen verweisen. |
| **ShoppingItem** | Artikel der gemeinsamen Einkaufsliste mit Name, optionaler Menge, Notizen, Punkten und Kaufstatus. Ein Kauf kann einem Mitglied und Kaufzeitpunkt zugeordnet sein. |
| **Expense** | Erfasste Ausgabe mit Betrag in CHF, Datum, optionaler Frist und optionalen Notizen. Die Zuordnung zur WG ergibt sich über das erfassende Mitglied. |
| **ExpenseShare** | Anteil eines ausgewählten Mitglieds an genau einer Ausgabe. Jeder Anteil hat einen Betrag, einen Zahlungsstatus und nach Bestätigung einen Zahlungszeitpunkt. Eine Ausgabe kann ohne Aufteilung bestehen. |
| **RoomieScore** | Berechnete und gespeicherte Monatswerte je WG und Mitglied. Sie ergeben sich aus Aufgabenabschlüssen, Einkäufen und Fristtreue. |

### Zustände und Übergänge

Die Zustandsdiagramme im ER-Modell halten auch die Ausnahmen fest, die bei einer Deaktivierung auftreten können.

| Objekt | Zustände und Übergänge |
| --- | --- |
| **Aufgabe** | Eine einmalige Aufgabe beginnt `OPEN`. Durch Zuweisung wechselt sie zu `ASSIGNED`, durch den Abschluss zu `DONE`. Ein neues Rotationsvorkommen wird direkt zugewiesen. Bei der Deaktivierung eines Mitglieds kann eine offene Zuweisung entfallen und eine Aufgabe wieder `OPEN` sein. Ein Wochenplan wählt nach Möglichkeit ein anderes aktives Mitglied. |
| **Einkaufsartikel** | `OPEN` → `BOUGHT`, wenn ein Mitglied den Kauf erfasst. Der Kaufzeitpunkt und die Person werden für die Punkteabrechnung erfasst. |
| **Ausgabenanteil** | `OPEN` → `PAID`, wenn das zugeordnete Mitglied den Anteil bestätigt. Die Fälligkeit stammt aus der Ausgabe. Eine Überfälligkeit lässt sich aus Frist und Zahlungsstatus ableiten. |
| **Mitgliedschaft** | `ACTIVE` → `INACTIVE`, wenn ein berechtigter WG-Admin ein reguläres Mitglied deaktiviert. Die Person verliert den Zugriff auf diese WG. Historische Beiträge und Zahlungen bleiben erhalten. |
| **Wochenplan** | Verwendet einen Wochentag und eine Reihenfolge. Ist kein aktives Mitglied der Reihenfolge verfügbar, kann der Plan pausieren. Ein unerledigtes Vorkommen verhindert ein zusätzliches Vorkommen desselben Plans. |

Die Rollen `MEMBER` und `ADMIN` gelten innerhalb der Mitgliedschaft. Der Super-Admin-Zugang ist eine separate Freigabe auf Kontoebene. Ausgabenanteile werden in ganzen Rappen berechnet. Bei CHF 100.00 für drei ausgewählte Personen entstehen in der übergebenen Reihenfolge Anteile von CHF 33.34, CHF 33.33 und CHF 33.33. Dadurch entspricht ihre Summe genau dem erfassten Betrag. [Ausgabenaufteilung](doc/guides/expense-shares.md) · [Wochenrotation](doc/guides/weekly-chore-rotation.md) · [Mitgliedschaft deaktivieren](doc/guides/member-deactivation.md)

## UI-Mockup

Die folgenden Mockups stammen aus der Entwurfsphase. Sie zeigen, wie die wesentlichen Aufgaben der Nutzerinnen und Nutzer in separaten, aufeinander abgestimmten Ansichten untergebracht werden sollten.

### Dashboard und WG-Übersicht

![Entwurf des Roomies-Dashboards](doc/mockups/mockup_1.png)

Die Startseite sollte persönliche Verpflichtungen und gemeinsame Informationen auf einen Blick zusammenführen. Die tatsächliche Oberfläche greift die Kartenstruktur auf. Sie zeigt den persönlichen Roomie Score, ein Monatsziel, die aktuelle Wettersituation, zugewiesene Aufgaben, offene Zahlungen und die Einkaufsliste.

### Haushaltsaufgaben und Rotation

![Entwurf der Aufgabenübersicht](doc/mockups/mockup_2.png)

Die Skizze gruppiert Aufgaben nach Verantwortlichkeit und Status. In der fertigen Aufgabenübersicht stehen Zuweisung, Frist und Punkte direkt beim jeweiligen Eintrag. Wochenpläne erscheinen als eigener Bereich, und der monatliche Vergleich liegt auf der Roomie-Score-Seite.

### Gemeinsame Ausgaben

![Entwurf der Finanzübersicht](doc/mockups/mockup_3.png)

Das Mockup setzt auf eine Übersicht mit offenen und bezahlten Beträgen. Die fertige Seite kombiniert Summenkarten, Filter und ausklappbare Ausgabenanteile. Das Erfassungsformular zeigt die gleichmässige Rappenaufteilung für die ausgewählten Mitglieder als Vorschau.

### KI-gestützte Erfassung

![Früher Entwurf für AI Flat Setup](doc/mockups/mockup_4.png)

Der ursprüngliche Entwurf zeigt die Idee, eine ganze WG aus einem Prompt vorzubereiten. Im realisierten Ablauf öffnet das Mitglied den KI-Assistenten, erzeugt einen Entwurf für einen einzelnen Eintrag und kann diesen vor der Bestätigung bearbeiten. Der gemeinsame Entwurfsgedanke bleibt als Vorschau mit menschlicher Kontrolle erhalten.

# Implementation

Roomies verwendet ein **SvelteKit-Frontend** mit Svelte 5 und ein **Spring-Boot-Backend** mit Java 25. Der Browser lädt die Oberfläche und sendet Formulare an SvelteKit. Der SvelteKit-Server ruft die REST-API auf. Spring Boot prüft die Anfrage, führt die jeweiligen Fachregeln aus und greift über Spring Data auf MongoDB Atlas zu. Die Trennung erlaubt es, dieselben Fachfunktionen über die UI und über Postman zu prüfen. [Frontend-Repository](https://github.com/blobyT1/roomies-frontend) · [Backend-Abhängigkeiten](pom.xml)

Die Anmeldung läuft über **Auth0 Universal Login** mit Authorization Code Flow und PKCE. Der Frontend-Server verwaltet die Sitzung über ein verschlüsseltes `HttpOnly`-Cookie und leitet den Access-Token beim API-Aufruf serverseitig weiter. Spring Security validiert Signatur, Aussteller, Zielgruppe und Gültigkeit des Tokens. Anschliessend bestimmen WG-Mitgliedschaft, Rolle und Aktion, welche Daten gelesen oder geändert werden dürfen. Die Prüfung im Backend gilt auch für direkte API-Aufrufe. [Backend-Authentifizierung](doc/guides/backend-authentication.md) · [SecurityConfiguration](src/main/java/ch/zhaw/roomies/config/SecurityConfiguration.java) · [HouseholdAccessService](src/main/java/ch/zhaw/roomies/service/HouseholdAccessService.java)

**Lokaler Start und Bereitstellung**

- **Backend.** Java 25 und der Maven Wrapper setzen den Build auf. Die lokale VS-Code-Startkonfiguration für Roomies REAL liest `.env` und `.env.real` als Prozessumgebung und startet das Backend auf `localhost:8081`. Auth0- und MongoDB-Werte werden lokal konfiguriert. [Lokale Startkonfiguration](doc/guides/demo-real-environments.md#start-in-vs-code)
- **Frontend.** Im Frontend-Repository installiert `npm ci` die Abhängigkeiten. `npm run dev` startet die Entwicklungsoberfläche üblicherweise auf `localhost:5173`. Die API-Basis-URL und die Auth0-Callback-URL müssen zu diesem lokalen Start passen. [Frontend-Einrichtung](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/README.md#einrichtung)
- **Container und Deployment.** Das Backend-Dockerfile baut das ausführbare Spring-Boot-JAR in einem Java-25-JDK-Stage. Das Laufzeitimage enthält das JAR und eine Java-25-JRE. Die manuell ausgelösten Deployment-Workflows erstellen die Containerimages, legen sie in GitHub Container Registry ab und deployen sie zu Azure App Service. Zugangsdaten werden zur Laufzeit oder über GitHub Secrets bereitgestellt. Der interne Zeitplan für Wochenrotationen kann Aufgaben verarbeiten, solange die Anwendung läuft. Beim Start prüft sie fällige Rotationen erneut. [Backend-Dockerfile](Dockerfile) · [Backend-Deployment](.github/workflows/deploy-azure.yml) · [Frontend-Deployment](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/.github/workflows/deploy-azure.yml)

**API-Dokumentation und Qualitätssicherung**

- Die Roomies-Postman-Collection dokumentiert **39 Routen** mit Parametern, Request-Bodys, Beispielantworten und Statuscode-Prüfungen. Für einen lokalen Test wird ein gültiger Auth0-Token als `accessToken` im Postman-Environment gesetzt. [Roomies-Collection](doc/postman/roomies-real.postman_collection.json) · [Postman-Anleitung](doc/postman/postman.md)
- JUnit und Mockito prüfen Fachregeln wie die Rappenaufteilung, Zustandswechsel, Wochenrotationen und die Score-Buchungen. MockMvc prüft HTTP-Verträge und rollenspezifische Zugriffe. Die Authentifizierungs-, Haushalts- und KI-Tests verwenden kontrollierte JWTs oder gemockte Abhängigkeiten. `mvnw.cmd clean verify` beziehungsweise `./mvnw clean verify` erstellt die Surefire-Berichte unter `target/surefire-reports/` und die JaCoCo-Berichte unter `target/site/jacoco/`. [Backend-Tests](src/test/java/ch/zhaw/roomies) · [CI-Workflow](.github/workflows/ci.yml)
- GitHub Actions testet Backend-Pushes auf `main` und Pull Requests mit Ziel `main`. Die Artefakte `surefire-reports` und `jacoco-report` stehen beim jeweiligen Workflow-Lauf zur Verfügung. Die Badges zeigen den zuletzt veröffentlichten erfolgreichen Messstand für bestandene Tests, Zeilenabdeckung und Verzweigungsabdeckung. Im Frontend prüfen `npm run test:auth` und `npm run build` die serverseitigen Anmelde- und API-Abläufe beziehungsweise den Produktionsbuild. [Backend-Actions](https://github.com/blobyT1/roomies/actions) · [Frontend-Tests](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/tests/auth.test.js)

## Frontend

Die Navigation bleibt über die Seiten hinweg gleich. Nach der Anmeldung wird eine verfügbare WG gewählt. Darauf beziehen sich Dashboard, Roomie Score, Weather, Chores, Shopping List, Finances, Members und Household. Die Ansicht passt die verfügbaren Aktionen an die eigene Rolle an. Helle und dunkle Darstellung sowie sechs Farbpaletten lassen sich getrennt einstellen. Die Auswahl wird im Browser gespeichert.

Für die folgenden Aufnahmen eignet sich eine WG mit Beispieldaten und mindestens zwei aktiven Mitgliedern. Die Nummern sind zugleich die vorgeschlagenen Dateinamen unter `doc/screenshots/`. Bei Aufnahmen von Mitgliedern, Adressen und Einladungen sind fiktive Namen und verdeckte aktive Join Codes sinnvoll. Die Beschreibungen geben an, welcher Ausschnitt und Zustand die jeweilige Funktion am klarsten zeigt.

### Einstieg und Onboarding

Die öffentliche Startseite führt zum Login. Nach der Anmeldung kann ein Konto eine WG anlegen oder einem bestehenden Haushalt mit Join Code beitreten. Bei einer Gründung entstehen die WG und ihre erste Admin-Mitgliedschaft. Danach stehen die Haushaltsansichten und, je nach Rolle, die Funktionen zur Mitgliederverwaltung zur Verfügung.

> **Screenshot 01 – Öffentlicher Einstieg** · `doc/screenshots/01-startseite.png`
>
> Abgemeldet die öffentliche Startseite mit der Begrüssung und dem Einstieg in Roomies aufnehmen. Der Anmeldeaufruf der regulären Anwendung soll sichtbar sein.

> **Screenshot 02 – WG gründen oder beitreten** · `doc/screenshots/02-onboarding.png`
>
> Angemeldet das Onboarding mit den beiden Formularen **Create Household** und **Join Household** zeigen. Die Felder für WG-Angaben und den Join Code sollen erkennbar sein. Das Codefeld kann leer bleiben.

### Dashboard

Die persönliche Startseite zeigt den Roomie Score mit seinen drei Kategorien, den aktuellen Rang und das persönliche Monatsziel. Darunter stehen das heutige Wetter am Haushaltsort, eigene zugewiesene Aufgaben und offene Zahlungen sowie die offenen Einkaufsartikel der WG. Die Karten verlinken auf die Detailseiten. Das Monatsziel wird im Browser je WG und Mitglied gespeichert.

> **Screenshot 03 – Dashboard mit persönlichem Ziel** · `doc/screenshots/03-dashboard-score.png`
>
> Als aktives Mitglied die obere Dashboard-Ansicht mit Navigation, Score-Ring, den drei Punktesummen und einem gesetzten Monatsziel aufnehmen. Ein vorhandener Fortschrittsbalken macht die Funktion sichtbar.

> **Screenshot 04 – Dashboard mit aktuellen Verpflichtungen** · `doc/screenshots/04-dashboard-alltag.png`
>
> Im selben Haushalt zum unteren Dashboard scrollen. Die Karte mit dem heutigen Wetter und die Übersichten zu Aufgaben, offenen Zahlungsanteilen und Einkaufsliste sollen sichtbare Beispiele enthalten.

### Chores und Wochenrotation

Aufgaben lassen sich über ihren Status filtern und seitenweise anzeigen. Ein Mitglied kann eine einmalige Aufgabe mit Titel, Punkten und Fälligkeit anlegen, einer aktiven Person derselben WG zuweisen oder selbst übernehmen. Das zugewiesene Mitglied schliesst die Aufgabe ab. Bei einer Wochenrotation legt die Person beim Erstellen zusätzlich den Wochentag und die Reihenfolge der Beteiligten fest. Die Rotationsübersicht zeigt den Plan, die aktuelle Aufgabe und die nächste Fälligkeit, soweit diese vorhanden sind.

> **Screenshot 05 – Aufgabenliste und Zuweisung** · `doc/screenshots/05-chores.png`
>
> Die Seite **Chores** mit aktiver WG, Statusfilter und mindestens einem offenen oder zugewiesenen Eintrag zeigen. Im Eintrag sollen Frist, Punkte und eine passende Aktion wie Zuweisen, selbst übernehmen oder abschliessen erkennbar sein. Falls mehrere Seiten bestehen, die Seitennavigation einbeziehen.

> **Screenshot 06 – Wochenrotation** · `doc/screenshots/06-wochenrotation.png`
>
> Auf **Chores** den Bereich mit einem bestehenden Wochenplan öffnen. Wochentag, Reihenfolge der Mitglieder und möglichst aktuelle Aufgabe oder nächster Termin sollen zu sehen sein. Alternativ das ausgefüllte Formular für eine wöchentliche Rotation mit mindestens zwei ausgewählten Mitgliedern zeigen.

### Shopping List

Die WG teilt sich eine Einkaufsliste. Mitglieder können Artikel mit Namen, optionaler Menge und Notizen sowie Shopping Points erfassen. Offene Artikel lassen sich als gekauft markieren. Die Oberfläche kann nach Status filtern und lädt die Einträge seitenweise. Der Kauf wird mit dem handelnden Mitglied und dem Kaufzeitpunkt gespeichert.

> **Screenshot 07 – Einkaufsliste** · `doc/screenshots/07-shopping-list.png`
>
> Auf **Shopping List** die ungefilterte Ansicht mit einem offenen und einem bereits gekauften Artikel aufnehmen. Mengenangabe, Punkte, Status und die Kaufaktion beim offenen Artikel sichtbar machen. Wenn möglich den Filter oder den geöffneten Erfassungsbereich mitzeigen.

### Finances

Die Finanzübersicht zeigt offene und bezahlte Beträge für die WG und für das handelnde Mitglied. Die Filter **My debts** und **Owed to me** beantworten unterschiedliche Fragen. Der erste zeigt eigene offene Anteile. Der zweite zeigt offene Anteile anderer Mitglieder an Ausgaben, die man selbst erfasst hat. Das Formular zeigt den Betrag, die ausgewählten Mitglieder und die Verteilung. In der Detailansicht einer Ausgabe sind die einzelnen Anteile und ihr Status sichtbar. Ein Mitglied kann einen ihm zugeordneten offenen Anteil als bezahlt bestätigen. Diese Funktion hält die Bestätigung in Roomies fest.

> **Screenshot 08 – Finanzübersicht und Zahlungsstatus** · `doc/screenshots/08-finances.png`
>
> Auf **Finances** die Summenkarten und Filter zeigen. Eine Ausgabe aufklappen, bei der offene und bezahlte Anteile mit Betrag und Status sichtbar sind. Wenn ein eigener offener Anteil vorhanden ist, die Schaltfläche zur Zahlungsbestätigung ins Bild nehmen.

> **Screenshot 09 – Ausgabe erfassen und aufteilen** · `doc/screenshots/09-finances-aufteilung.png`
>
> Das geöffnete Formular zum Erfassen einer Ausgabe mit Beispielbetrag und mehreren ausgewählten Mitgliedern aufnehmen. Die Aufteilungsvorschau in CHF soll sichtbar sein, etwa CHF 100.00 unter drei Beteiligten. Das Formular kann für die Aufnahme vor dem Speichern stehen bleiben.

### Roomie Score

Der Roomie Score ist die Summe der **Chore Points**, **Shopping Points** und **Reliability Points** eines Mitglieds im ausgewählten Monat. Für die Monatszuordnung zählt der Zeitpunkt des Abschlusses, des Kaufs oder der bestätigten Zahlung. Die Zuordnung erfolgt für den Kalendermonat in `Europe/Zurich`. Das Frontend kann zwischen Monaten wechseln und zeigt die Rangliste, Monatsgewinner und die eigenen Einzelbuchungen. Bei gleicher Punktzahl teilen sich Mitglieder den Rang.

| Punkteart | Regel |
| --- | --- |
| **Chore Points** | Beim Abschluss einer Aufgabe zählen die hinterlegten 1, 3, 5, 10 oder 15 Punkte für das zugewiesene Mitglied. |
| **Shopping Points** | Beim Kauf eines Artikels zählen die hinterlegten 1 bis 5 Punkte für die Person, die ihn als gekauft markiert. |
| **Reliability Points** | Eine bis zum Fälligkeitstag erledigte Aufgabe bringt 1 zusätzlichen Punkt. Ein bis zum Fälligkeitstag bestätigter Ausgabenanteil mit Frist bringt 3 Punkte. Spätere Aktionen bringen keinen Zuverlässigkeitspunkt. |

Die persönliche Abrechnung zeigt die Einträge mit Zeitpunkt, Titel, Kategorie, Grund und Punktzahl. Sie nutzt dieselbe Berechnung wie die Rangliste. Damit lässt sich beispielsweise ein Aufgabenabschluss mit separatem Zuverlässigkeitspunkt nachvollziehen. [Berechnung und Monatswerte](src/main/java/ch/zhaw/roomies/service/RoomieScoreService.java) · [Score-API in Postman](doc/postman/roomie-score.postman_collection.json)

> **Screenshot 10 – Monatsrangliste** · `doc/screenshots/10-roomie-score-rangliste.png`
>
> Die Seite **Roomie Score** mit sichtbarem Monatsfilter und einer Rangliste mit mehreren Mitgliedern aufnehmen. Einen Monat mit tatsächlichen Buchungen auswählen, damit Punkteteilung und Kennzeichnung des Monatsgewinners erkennbar sind.

> **Screenshot 11 – Persönliche Punkteabrechnung** · `doc/screenshots/11-roomie-score-abrechnung.png`
>
> Im selben Bereich zu **Meine Punkteabrechnung** scrollen. Geeignet sind mindestens zwei Buchungen mit unterschiedlicher Kategorie oder Grund. Titel, Datum und einzelne Punkte sollen lesbar sein.

### Weather

Die Wetteransicht zeigt die aktuelle Lage und eine Vorhersage für fünf Tage am Ort der ausgewählten WG. Angaben wie Wetterzustand, Temperatur und Niederschlag fliessen in regelbasierte Haushaltstipps ein. Die Seite zeigt Abrufzeitpunkt und Quellen. Im Dashboard ist der Ausschnitt auf den heutigen Tag zugeschnitten.

> **Screenshot 12 – Wettervorhersage und Haushaltstipp** · `doc/screenshots/12-weather.png`
>
> Die Seite **Weather** für eine WG mit eindeutigem Schweizer Ort aufnehmen. Ortsname, aktuelle Wetterwerte, Tagesprognosen und ein Haushaltstipp sollen sichtbar sein. Quellenzeile und Abrufzeitpunkt nach Möglichkeit einbeziehen.

### Household, Members und Super-Admin

Unter **Household** sehen Mitglieder die Angaben ihrer WG. Admin-Members können im Einladungsbereich einen neuen Join Code erzeugen und teilen. Der neue Code ersetzt den bisherigen. Auf **Members** sind die Rollen und Mitgliedsstatus sichtbar. Ein WG-Admin kann reguläre aktive Mitglieder der eigenen WG deaktivieren. Deren Beiträge bleiben in der Historie erhalten. [Onboarding und Einladungen](doc/guides/household-onboarding.md) · [Mitgliederstatus](doc/guides/member-deactivation.md)

Der **Super-Admin** ist eine zusätzliche, kontobasierte Freigabe. Die Ansicht zeigt ein WG-Verzeichnis und die Mitglieder des ausgewählten Haushalts. Über **Als … öffnen** kann ein freigeschaltetes Konto zeitweise in den Kontext eines aktiven Mitglieds wechseln. Ein Hinweis in der Oberfläche macht den Kontextwechsel sichtbar. Die normalen WG-Ansichten bleiben auf den gewählten Kontext beschränkt. [Super-Admin in der Anwendung](doc/guides/household-authorization.md#super-admin-in-real)

> **Screenshot 13 – WG-Details und Einladungsbereich** · `doc/screenshots/13-household-admin.png`
>
> Als Admin-Member **Household** mit einer Beispiel-WG öffnen. WG-Angaben und den Bereich zum Erneuern des Join Codes zeigen. Einen gültigen Code nur verdeckt abbilden.

> **Screenshot 14 – Mitglieder und Rollen** · `doc/screenshots/14-members.png`
>
> Als Admin-Member **Members** öffnen. Mindestens einen Admin und ein reguläres Mitglied mit Rolle und Status zeigen. Bei einem aktiven regulären Mitglied soll die Deaktivierungsaktion erkennbar sein. Eine bereits deaktivierte Beispielmitgliedschaft kann den Zustand zusätzlich zeigen.

> **Screenshot 15 – Super-Admin-Kontext** · `doc/screenshots/15-super-admin.png`
>
> Mit dem freigeschalteten Konto **Super-Admin** öffnen. Eine Beispiel-WG wählen und die Liste der Mitglieder mit Kontextaktion **Als … öffnen** zeigen. Falls du den aktiven Kontext statt der Auswahlliste zeigen möchtest, nimm die Zielansicht mit sichtbarem Kontextbanner und **Modus beenden** auf.

### Roomies Chat und KI-Vorschau

Der Chat ist in den WG-Ansichten erreichbar. Er zeigt Vorschläge für Fragen zu Aufgaben, Einkauf und Finanzen. Über **Mit KI erstellen** öffnet sich die Auswahl zwischen Aufgabe, Einkaufsartikel und Ausgabe. Nach der Eingabe erscheint ein Formular zur Kontrolle. In der Vorschau lassen sich Vorschläge ergänzen oder korrigieren und anschliessend bestätigen. [Technische Umsetzung der KI-Funktionen](#ki-funktionen)

> **Screenshot 16 – KI-Chat mit einer Frage zu WG-Daten** · `doc/screenshots/16-ai-chat.png`
>
> In einer Beispiel-WG **Roomies Chat** öffnen und eine Frage mit passenden vorhandenen Daten stellen, etwa «Welche Aufgaben sind offen?». Frage und Antwort sollen gemeinsam sichtbar sein. Eine Antwort mit konkreten Einträgen eignet sich für diese Aufnahme.

> **Screenshot 17 – KI-Entwurf für eine Aufgabe** · `doc/screenshots/17-ai-entwurf-aufgabe.png`
>
> **Mit KI erstellen** öffnen, den Typ Aufgabe wählen und zum Beispiel «Bad bis morgen putzen, 5 Punkte» eingeben. Den erzeugten Entwurf mit Titel, Punkten, Frist und Bestätigungsschaltfläche vor dem Speichern aufnehmen.

> **Screenshot 18 – KI-Entwurf für einen Einkauf** · `doc/screenshots/18-ai-entwurf-einkauf.png`
>
> Einen Einkauf mit Mengenangabe vorschlagen lassen, etwa «2 Liter Hafermilch auf die Einkaufsliste, 2 Punkte». Die editierbaren Angaben für Name, Menge und Punkte im Entwurf zeigen.

> **Screenshot 19 – KI-Entwurf für eine Ausgabe** · `doc/screenshots/19-ai-entwurf-ausgabe.png`
>
> Einen Ausgabenentwurf für Beispielmitglieder mit Betrag und Datum erzeugen, etwa «Ich habe heute CHF 24.80 für Putzmittel bezahlt. Teile es mit [Name].» In der Vorschau sollten der übernommene CHF-Betrag, die Teilnehmerauswahl und die Aufteilung erkennbar sein. Bei Bedarf Beteiligte vor der Aufnahme ergänzen.

## KI-Funktionen

Das Backend bindet das ZHAW OpenAI-kompatible Gateway über **Spring AI 2.0.2** und den gemeinsamen `ChatClient` an. Standardmässig wählt die Konfiguration `gpt-6-luna`. `OPENAI_MODEL` erlaubt eine andere Modellwahl. Der Schlüssel `OPENAI_API_KEY` bleibt in der Backend-Umgebung. Die Anwendung verwendet das Modell beim ausdrücklichen Aufrufen einer KI-Funktion. Aufgaben, Einkaufsartikel und Ausgaben können auch über die normalen Formulare erfasst werden. [ChatClientConfig](src/main/java/ch/zhaw/roomies/config/ChatClientConfig.java) · [Anwendungskonfiguration](src/main/resources/application.properties)

### Aufgabentitel vorschlagen

Der API-Endpunkt `POST /api/ai/chores/suggest-title` verwendet Titel und optionale Notizen, um einen kurzen, präzisen Titel vorzuschlagen. Die Antwort enthält den Vorschlag und `aiGenerated`. Bei einer fehlerhaften oder ausbleibenden Antwort des Modells kann der ursprüngliche Titel als Fallback zurückgegeben werden. Der Aufruf erzeugt keinen Aufgabeneintrag. Dieses frühe KI-Feature kann über die API geprüft werden. [Controller](src/main/java/ch/zhaw/roomies/controller/AiChoreController.java) · [Titelservice](src/main/java/ch/zhaw/roomies/service/AiChoreSuggestionService.java) · [Postman-Beispiel](doc/postman/ai-chore-suggestions.postman_collection.json)

### Fragen zur WG im KI-Chat

Der Chat beantwortet Fragen zu vorhandenen **Aufgaben, Einkaufsartikeln und Ausgaben der aktiven WG**. Beispielanfragen sind «Welche Aufgaben sind noch offen?», «Wer hat die Hafermilch als gekauft markiert?» oder «Welche Anteile von meinen Ausgaben sind noch offen?». Personen können mit Namen genannt werden. Bei mehrdeutigen Namen kann der Chat nachfragen.

Das Backend autorisiert den Haushalt vor dem Modellaufruf. Die drei lesenden Tools erhalten den geprüften WG- und Mitgliedskontext serverseitig. Sie geben begrenzte, zweckgebundene Resultate zurück. Finanzsummen berücksichtigen alle passenden Anteile, auch wenn die sichtbare Trefferliste gekürzt ist. Das kurze Gesprächsgedächtnis bleibt im Arbeitsspeicher und wird nach Konto, WG und Unterhaltung zugeordnet. [Chatservice](src/main/java/ch/zhaw/roomies/service/AiChatService.java) · [Suchwerkzeuge](src/main/java/ch/zhaw/roomies/tools) · [Chat-Oberfläche](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/src/lib/RoomiesChat.svelte)

### Einzelne Einträge mit KI vorbereiten

Im selben Chat öffnet das Mitglied **Mit KI erstellen** und wählt Aufgabe, Einkauf oder Ausgabe. Der Dienst extrahiert die Angaben in einen strukturierten Entwurf. Ein Aufgabenvorschlag umfasst etwa Titel, Punkte und Fälligkeit. Beim Einkauf sind Menge und Notizen optional. Bei Ausgaben übernimmt der Dienst einen CHF-Betrag nur, wenn er eindeutig in der Eingabe steht. Teilnehmende werden mit aktiven Mitgliedern der ausgewählten WG abgeglichen. Offene Felder bleiben in der Vorschau sichtbar und können ergänzt werden.

1. Die Person beschreibt den gewünschten Eintrag in einem Satz und startet die Entwurfserstellung.
2. Im Formular prüft und bearbeitet sie die vorgeschlagenen Angaben. Bei einer Ausgabe kontrolliert sie zusätzlich Betrag, Beteiligte und Aufteilung.
3. Erst die ausdrückliche Bestätigung ruft den normalen Erstellungsendpunkt auf. Vor dem Speichern werden Sitzung, WG-Kontext, Entwurf und Eingaben erneut geprüft.

Ein kurzlebiges Entwurfsticket bindet die Bestätigung an die Sitzung, den aktuellen Haushalt und die Art des Eintrags. Der SvelteKit-Server prüft es vor der Speicherung und nimmt ein erfolgreich verwendetes Ticket kein zweites Mal an. [Entwurfservice](src/main/java/ch/zhaw/roomies/service/AiCreationDraftService.java) · [Vorschau im Frontend](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/src/lib/AiCreationDraft.svelte) · [Bestätigung im SvelteKit-Server](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/src/routes/api/ai/drafts/confirm/%2Bserver.js)

## Optionale Anforderungen

Die folgenden Erweiterungen gehen über das einfache Erfassen und Anzeigen von Datensätzen hinaus. Die Referenzen zeigen, wo die Regeln umgesetzt sind.

| Erweiterung | Umsetzung und Referenz |
| --- | --- |
| **Komplexeres Datenmodell** | Acht Dokumenttypen bilden den Haushalt mit Mitgliedschaften, Aufgaben und Wochenplänen, Einkaufsartikeln, Ausgaben, Anteilen und berechneten Monatswerten ab. Ein Wochenplan und seine einzelnen Vorkommen haben unterschiedliche Zuständigkeiten. Ausgabenanteile erlauben Teilgruppen und Rappenaufteilung. [ER-Modell](doc/diagrams/neu_er-modell.drawio.svg) · [Rotationservice](src/main/java/ch/zhaw/roomies/service/ChoreRotationService.java) · [Ausgabenservice](src/main/java/ch/zhaw/roomies/service/ExpenseService.java) |
| **Umfangreiches Frontend** | Die Anwendung kombiniert eine persönliche Startseite, responsive Fachansichten, kontextbezogene Formulare, eigene Monatsziele, Filter und Seitennavigation. Die Finanzvorschau und bearbeitbare KI-Entwürfe geben Rückmeldung vor dem Speichern. [Dashboard](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/src/routes/%2Bpage.svelte) · [Monatsziel](https://github.com/blobyT1/roomies-frontend/blob/33aa7323262b42d96a0f5b20afcb32e6ec36bcb7/src/lib/MonthlyGoal.svelte) |
| **Anbindung eines Drittsystems** | Open-Meteo liefert Geocoding und eine Wetterprognose für den eindeutigen Schweizer Haushaltsort. Geocoding und Prognosen werden zwischengespeichert. Haushaltsregeln leiten Hinweise aus dem Wetter ab. Kurze Timeouts und getrennte Fehlerzustände halten die übrigen Ansichten nutzbar. [WeatherService](src/main/java/ch/zhaw/roomies/service/WeatherService.java) · [HouseholdTipService](src/main/java/ch/zhaw/roomies/service/HouseholdTipService.java) |
| **WG-bezogene Benutzerverwaltung** | Eine Auth0-Identität kann mehreren WGs angehören und dort unterschiedliche Rollen haben. Zeitlich begrenzte Join Codes erlauben den Beitritt. Deaktivierung entzieht den Zugriff, während Historie und Buchungen erhalten bleiben. Der Super-Admin-Kontext ist separat freigegeben und auf ein aktives Mitglied gebunden. [OnboardingService](src/main/java/ch/zhaw/roomies/service/OnboardingService.java) · [MemberService](src/main/java/ch/zhaw/roomies/service/MemberService.java) · [SuperAdminFilter](src/main/java/ch/zhaw/roomies/config/SuperAdminFilter.java) |
| **Komplexere Datenbankabfragen** | Aufgaben, Einkaufsartikel und Ausgaben werden serverseitig gefiltert und seitenweise geladen. MongoDB-Aggregationen gruppieren Aufgaben und Zahlungsanteile nach Status. Die Finanzübersicht ermittelt gefilterte Seiten und Summen über die passenden Ausgaben und Anteile. Die Summen werden als Rappenwerte ausgegeben. [Chore-Statusaggregation](doc/guides/chore-status-aggregation.md) · [Zahlungsaggregation](doc/guides/expense-share-payment-aggregation.md) · [ExpensePageService](src/main/java/ch/zhaw/roomies/service/ExpensePageService.java) |
| **Detaillierte Projektdokumentation** | Das Projektboard organisiert die Arbeit nach Iterationen. Die Issues dokumentieren Anforderungen, beispielsweise Pagination, KI-Entwürfe, Wetter und die API-Dokumentation. Die Postman-Beispiele und die Fachnotizen im Repository erläutern, wie man die Funktionen aufrufen und prüfen kann. [Projektboard und Backlog](https://github.com/users/blobyT1/projects/4) · [Pagination #79](https://github.com/blobyT1/roomies/issues/79) · [KI-Entwürfe #87](https://github.com/blobyT1/roomies/issues/87) · [Wetter #88](https://github.com/blobyT1/roomies/issues/88) · [Postman #90](https://github.com/blobyT1/roomies/issues/90) |

# Fazit

Roomies führt die Koordination von Aufgaben, Einkäufen und Ausgaben in einer WG zusammen. Beim Umsetzen zeigte sich, wie eng die Alltagssicht mit den Berechtigungen und dem Datenmodell zusammenhängt. Eine bezahlte Ausgabe muss beispielsweise in einzelne Anteile zerlegt werden, damit klar ist, wessen Zahlung bestätigt wurde. Dieselbe Zuordnung ermöglicht eine nachvollziehbare Punktebuchung und schützt die Daten vor Zugriffen aus anderen WGs.

Der Roomie Score ist durch die Abrechnung der Einzelbeiträge konkret nutzbar. Die KI ergänzt die manuelle Bedienung bei klar abgegrenzten Fragen und Entwürfen. So kann die Anwendung mit einfachen Formularen eingesetzt werden und zusätzlich dort Zeit sparen, wo Informationen aus mehreren Listen zusammenkommen oder Angaben aus einem Satz übernommen werden sollen.

## Stand der Implementation

Der aktuelle Stand deckt Anmeldung, WG-Gründung, Beitritt und Mitgliederverwaltung, Aufgaben und Rotation, Einkauf, Ausgabenaufteilung und Zahlungsbestätigung ab. Dashboard, persönliche Monatsziele, Roomie Score mit Rangliste und Einzelbuchungen, Wetter und KI-Assistenz ergänzen den WG-Alltag. Die Einrichtung für lokale Entwicklung und Azure, die automatisierten Tests und die Postman-Collection sind im Repository dokumentiert.

Die früh im Projekt skizzierten freiwilligen Community Points, Streaks, Achievements und das KI-Setup einer vollständigen WG bleiben mögliche Erweiterungen. Für die Weiterentwicklung sind die folgenden Schritte sinnvoll. Der Stand der Arbeitspakete steht im Projektboard. [Projektboard und Backlog](https://github.com/users/blobyT1/projects/4) · [GitHub-Issues](https://github.com/blobyT1/roomies/issues)

| Nächster Schritt | Was überprüft oder entschieden werden soll |
| --- | --- |
| **Kernabläufe mit WG-Mitgliedern evaluieren** | In einem geführten Test den Beitritt, eine Rotationsaufgabe, einen Einkauf und eine aufgeteilte Ausgabe beobachten. Rückfragen und Abbrüche mit den KPI-Hypothesen abgleichen. |
| **Browserabläufe absichern** | Rollenwechsel, den eigenen Zahlungsanteil und den Weg vom KI-Entwurf bis zum Speichern als zusammenhängende Browserabläufe überprüfen. Die vorhandenen Backend- und Frontend-HTTP-Tests bilden die Grundlage. |
| **Score und Motivation anhand von Rückmeldungen weiterentwickeln** | Ermitteln, ob persönliche Ziele und Einzelbuchungen helfen und welche weiteren Beiträge messbar abgebildet werden könnten. Freiwillige Beiträge oder zusätzliche Auszeichnungen erst auf Basis klarer Regeln ergänzen. |
| **Grösseres KI-Onboarding prüfen** | Entscheiden, ob ein gemeinsamer WG-Entwurf einen relevanten Zeitgewinn gegenüber dem bestehenden Onboarding und bestätigten Einzeleinträgen bietet. Ein solcher Entwurf müsste jede Änderung transparent zur Prüfung vorlegen. |
