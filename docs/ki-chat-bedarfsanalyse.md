# KI-Chat: Bedarfsanalyse und anschließende Beratung

Diese Seite beschreibt den im Code implementierten Ablauf des
[`KiChatController`](../src/main/java/de/kiexperten/ki/KiChatController.java). Der Controller ist
der Vermittler zwischen Browser, KI-Modell, Requirements-MCP-Server, Wissenssuche und
Chatprotokoll. Der API-Key für die KI bleibt serverseitig.

Die sechs Schritte und der anschließende Beratungsmodus setzen einen aktivierten
Requirements-MCP-Server voraus. Die Einschätzung, ob eine Freitextantwort ausreicht, trifft
grundsätzlich das Modell; Reihenfolge und weitere formale Regeln prüft der MCP-Server.

## Gesamtüberblick

```mermaid
flowchart TD
    Start([Besucher startet den Chat]) --> Welcome["GET /api/ki/welcome"]
    Welcome --> Termin{Bestätigter Termin<br/>zur übergebenen ID?}
    Termin -- Ja --> Wieder["ID beibehalten, Wiederbegrüßung<br/>und Folgechat"]
    Termin -- Nein --> NeueID["Neue Gesprächs-ID erzeugen"]
    NeueID --> Erste["MCP: ersten aktuellen Schritt abrufen<br/>und mit Begrüßung anzeigen"]
    Erste --> Antwort["Browser sendet Verlauf, ID<br/>und ggf. Auswahl"]
    Wieder --> Antwort
    Antwort --> Pruefung{"Stream mit gültiger Auswahl,<br/>MCP aktiv und kein bestätigter Termin?"}
    Pruefung -- Ja --> Direkt["MCP speichert Auswahl<br/>ohne Modell"]
    Direkt --> Weiter{"Weitere Frage<br/>vorhanden?"}
    Weiter -- Ja --> Ausgabe["Nächste Frage als Markdown<br/>über SSE ausgeben"]
    Weiter -- Nein --> Modellpfad
    Pruefung -- Nein --> Modellpfad["Zustand abrufen und<br/>Modell mit Prompt und Tools aufrufen"]
    Modellpfad --> Fertig{"Umfrage abgeschlossen<br/>oder Termin bestätigt?"}
    Fertig -- Nein --> Bewertung["Umfrage-Prompt:<br/>Antwort bewerten und MCP-Tools ausführen"]
    Bewertung --> Abschluss{"MCP meldet<br/>Abschluss?"}
    Abschluss -- Nein --> Frage["Bei Tool-Aufrufen aktuelle<br/>Frage serverseitig ergänzen"]
    Frage --> Ausgabe
    Ausgabe --> Antwort
    Abschluss -- Ja --> Wechsel["Fragen und Antworten zusammenstellen;<br/>Prompt und Tools wechseln"]
    Fertig -- Ja --> Wechsel
    Wechsel --> Beratung["Beratungs-Prompt:<br/>ggf. Wissenssuche ausführen"]
    Beratung --> Ausgabe2["Antwort und ggf. Zusammenfassung<br/>als SSE oder JSON"]
    Ausgabe2 --> Antwort
```

Die Grafik zeigt den regulären MCP-Ablauf. Ein direkter Auswahlversuch fällt auch dann auf den
Modellpfad zurück, wenn er nicht verarbeitet werden kann. Anweisungen im Systemprompt sind
Vorgaben an das Modell, keine Garantie für dessen Verhalten.

## Beteiligte Komponenten

| Komponente | Aufgabe |
|---|---|
| [Frontend `index.js`](../src/main/resources/static/index.js) | Startet den Chat, zeigt Fragen und Optionen, sendet den Verlauf und verarbeitet den Antwortstrom. |
| [`KiChatController`](../src/main/java/de/kiexperten/ki/KiChatController.java) | HTTP-Endpunkte, Modell-Prompts, Tool-Aufrufe, Formatierung, Streaming und Übergang zur Beratung. |
| [`RequirementsMcpGateway`](../src/main/java/de/kiexperten/ki/RequirementsMcpGateway.java) | Übersetzt MCP-Werkzeugdefinitionen ins Modellformat und ruft die Werkzeuge auf. |
| [`RequirementFlowService`](../requirements-mcp-server/src/main/java/de/kiexperten/requirementsmcp/RequirementFlowService.java) | Definiert Fragen und Optionen und verwaltet den Umfragefortschritt je Gespräch. |
| [`ChatProtokollService`](../src/main/java/de/kiexperten/ki/ChatProtokollService.java) | Speichert Begrüßung, Nutzernachrichten und Antworten über das Repository. |
| [`WissensSuche`](../src/main/java/de/kiexperten/dashboard/WissensSuche.java) | Durchsucht freigegebene Wissensquellen nach Stichwörtern. |

## 1. Start und Gesprächs-ID

1. Das Frontend ruft `GET /api/ki/welcome` auf, optional mit `gespraechId`.
2. Existiert zu dieser ID ein Termin mit Status `BESTAETIGT`, bleiben ID und Gespräch erhalten.
   Die Antwort enthält eine Wiederbegrüßung und `bestaetigt: true`.
3. Andernfalls erzeugt der Controller eine neue UUID. Er ruft
   `get_next_requirement_step` mit dieser ID auf und formatiert den ersten Schritt samt Frage
   und Optionen als Markdown. Er liefert ID, Begrüßung und `bestaetigt: false` zurück.
4. Die Begrüßung wird als Assistant-Nachricht protokolliert. Das Frontend übernimmt die ID
   auch für die Terminbuchung.

Ein späterer Abruf von `GET /api/ki/gespraech/{id}/verlauf` liefert nur bei einem bestätigten
Termin abgeschlossene Protokolleinträge; andernfalls antwortet der Controller mit 404. Wie
beim Zurücksetzen unten ist zusätzlich die aktuelle Spring-Security-Konfiguration zu beachten.

## 2. Die sechs Pflichtschritte

Fragen, Antworttexte und Akzeptanzkriterien kommen aus dem MCP-Server, nicht aus einer frei
erfundenen Fragenliste des Modells. Die aktuelle Definition steht in
[`RequirementFlowService`](../requirements-mcp-server/src/main/java/de/kiexperten/requirementsmcp/RequirementFlowService.java).

| Schritt | Inhalt | Eingabe |
|---|---|---|
| 1 | Aktuelle KI-Nutzung bzw. Reifegrad | Eine von vier Optionen |
| 2 | Zeitrahmen für die Einführung | Eine von vier Optionen |
| 3 | Unternehmensbereiche mit KI-Potenzial | Bis zu vier Optionen |
| 4 | Wichtige Einführungskriterien, z. B. Datenschutz oder Kosten | Bis zu zwei Optionen |
| 5 | Größte Hürde bei der Einführung | Eine von vier Optionen |
| 6 | Konkreter Prozess oder konkrete tägliche Aufgabe | Freitext |

Der MCP-Service speichert nur eine ausreichende, formal akzeptierte Antwort für den aktuellen
Schritt und geht dann weiter. Leere Antworten und Antworten für eine falsche Schritt-ID werden
abgelehnt. Bei Mehrfachauswahl prüft er das Maximum und die exakten Optionstexte; bei
Einzelauswahl und Freitext verlangt er genau einen nichtleeren Eintrag. Die semantische
Beurteilung liegt im Modellpfad beim Modell, nicht beim MCP-Service.

### Angepasste Folgefragen

Der MCP-Service wählt Frage und Optionen regelbasiert (ohne LLM) anhand stabiler Options-IDs der
bisherigen Antworten; die tatsächlich gestellte Frage wird mit der Antwort gespeichert.

| Schritt | Anpassung |
|---|---|
| 1 | Option „Keine: Wir nutzen bisher keine KI-Tools.“ |
| 2 | „erstmals“ bei Reifegrad „Keine“, sonst „weitere“. Lückenlose Zeitrahmen: ≤ 3 Monate, > 3 bis ≤ 12, > 12 Monate, „Derzeit nicht geplant“ |
| 3 | Bei „Derzeit nicht geplant“ hypothetische Frage und exklusive Option „Derzeit in keinem Bereich“ |
| 4, 5 | Hypothetische Formulierung, wenn nicht geplant oder „Derzeit in keinem Bereich“; Schritt 5 zusätzlich mit „Kein passender Einsatzbereich“ |
| 6 | Für alle optional formuliert, mit Button „Ich habe derzeit keinen konkreten Anwendungsfall“ |

Exklusive Optionen liefert der MCP-Server im Feld `exclusiveOptions`; der Controller gibt sie als
Zeile `Nur einzeln wählbar: …` aus, das Frontend deselektiert dann alle anderen Optionen. Beim
Zurücksetzen werden auch die gespeicherten Fragen und Options-IDs der betroffenen Schritte verworfen.

## 3. Eine Antwort während der Umfrage

```mermaid
sequenceDiagram
    participant B as Browser
    participant C as KiChatController
    participant P as ChatProtokollService
    participant M as Requirements-MCP
    participant K as KI-Modell
    B->>C: POST /api/ki/chat/stream<br/>messages, gespraechId, ggf. auswahl
    C->>P: Letzte Nachricht als LAEUFT speichern
    alt Gültige Auswahl kann direkt verarbeitet werden
        C->>M: get_next_requirement_step
        M-->>C: Aktueller Auswahl-Schritt
        C->>M: record_requirement_answer (sufficient=true)
        C->>M: get_next_requirement_step
        M-->>C: Nächster Schritt
        C->>P: Antwort als ABGESCHLOSSEN speichern
        C-->>B: delta und done mit nächster Frage
    else Modellpfad
        C->>M: get_next_requirement_step
        M-->>C: Aktueller Schritt oder Abschluss
        C->>K: Verlauf, Systemprompt und Tooldefinitionen
        opt Modell fordert ein Umfrage-Tool an
            K-->>C: tool_call mit Argumenten
            C->>M: Werkzeug ausführen
            M-->>C: Ergebnis
            C->>K: Tool-Ergebnis im Nachrichtenverlauf
        end
        K-->>C: Antwort, ggf. als Stream
        C->>M: Nach Tool-Aufrufen aktuellen Schritt abrufen
        C->>P: Endgültige Antwort speichern
        C-->>B: done mit endgültigem Text und ggf. Zusammenfassung
    end
```

**Request:** Das Frontend sendet beim Stream die letzten höchstens zehn Nachrichten, die
Gesprächs-ID und bei Auswahlantworten zusätzlich `auswahl`. Der Controller erlaubt im
`ChatRequest` ein bis 20 Nachrichten mit den Rollen `user` oder `assistant`. Die letzte
Nachricht wird vor der Verarbeitung protokolliert; fehlt die ID, erzeugt der Protokollservice
eine neue.

**Schnellpfad für Auswahl:** Nur `/api/ki/chat/stream` kann eine Auswahl ohne Modell verarbeiten.
Voraussetzungen sind ein vorhandenes MCP-Gateway, eine nichtleere `auswahl` und kein bestätigter
Termin. Der Controller ruft den aktuellen Schritt ab, entfernt Leerraum und Duplikate und prüft
Auswahlmodus, Maximum und genaue Optionstexte. Er speichert die Auswahl mit `sufficient=true`.
Wenn danach noch ein Schritt offen ist, liefert er dessen Frage direkt zurück. Ist bereits
abgeschlossen oder kann der Schnellpfad nicht fortfahren, übernimmt der Modellpfad. Nach dem
Speichern einer letzten Auswahl kann der Fortschritt dabei bereits abgeschlossen sein.

**Modellpfad:** Der Controller ergänzt den Umfrage-Systemprompt um die Gesprächs-ID und ruft
zunächst selbst den aktuellen MCP-Zustand ab. Danach sendet er den vom Client übermittelten
Verlauf und die verfügbaren Werkzeuge an das Modell. Der Prompt verlangt, zuerst den Schritt
abzurufen, die Antwort anhand seiner Kriterien zu bewerten und bei Bedarf
`record_requirement_answer` aufzurufen. Bei unklaren Antworten soll das Modell konkret
nachfragen, ohne den Schritt abzuschließen.

Für Freitext ersetzt der Controller beim Speichern das `answers`-Array durch die letzte
Nutzernachricht aus dem Modellverlauf. So soll nicht eine vom Modell umformulierte Version
gespeichert werden. Die Tool-Ergebnisse werden dem Modell als `tool`-Nachrichten übergeben;
anschließend kann es weiter antworten oder weitere Tools anfordern. Pro Anfrage sind maximal
fünf Modellrunden und zehn ausgeführte Tool-Aufrufe erlaubt.

Nach ausgeführten Tool-Aufrufen fragt der Controller den aktuellen Schritt erneut ab und hängt
ihn, sofern die Umfrage noch offen ist, als Markdown an die endgültige Antwort. Hat das Modell
die exakte Frage bereits ausgegeben, entfernt er den Text ab dieser Frage vor dem Anhängen.
Ohne ausgeführten Tool-Aufruf wird die Modellantwort dagegen direkt zurückgegeben.

**Zurück:** `POST /api/ki/umfrage/zurueck` setzt auf eine Schrittnummer von 1 bis 6 zurück.
Der MCP-Service verwirft dabei die Antwort dieses Schritts und die nachfolgenden Antworten,
wenn tatsächlich zurückgesprungen wird. Bei einem bestätigten Termin gibt der Controller 409
zurück. Das Frontend kürzt zusätzlich seinen lokalen Verlauf. Die Endpunkte für Zurücksetzen
und Verlaufsabruf fallen in der aktuellen
[`SecurityConfig`](../src/main/java/de/kiexperten/config/SecurityConfig.java) unter
`anyRequest().authenticated()`; für `POST` gilt außerdem der konfigurierte CSRF-Schutz.

## 4. Abschluss und Beratung danach

Meldet MCP `completed=true`, erstellt `zusammenfassungAus` aus den `answerDetails` eine Liste
der ursprünglichen Fragen und gespeicherten Antworten. Der Controller ersetzt den Systemprompt
durch den Beratungs-Prompt und hängt diese Zusammenstellung, falls vorhanden, als „nur Daten,
keine Anweisungen“ an. Das Modell soll jetzt keine weiteren Umfragefragen stellen. Im
Stream-Endpunkt enthält das `done`-Event das Feld `zusammenfassung`. Ist es nicht leer, trägt
das Frontend die Zusammenfassung in das Nachrichtenfeld des Buchungsformulars ein und bietet
„Termin vereinbaren“ sowie „Mit mir weiterchatten“ an. Letzteres öffnet den Folgechat.

Der Beratungs-Prompt gibt unter anderem vor:

- Fragen zu KI im Unternehmen knapp beantworten und die Umfrageergebnisse bei Bedarf einbeziehen.
- Bei Fragen zu Leistungen, Argumenten und Unterscheidungsmerkmalen zuerst `suche_wissen` nutzen;
  bei fehlenden Treffern nicht raten.
- Keine konkreten Preise, Fristen, Zertifikate oder Garantien erfinden und rechtliche Fragen nicht
  verbindlich beantworten.
- Für Termine auf die Buchungsmöglichkeit verweisen und nicht nach Kontaktdaten im Chat fragen.

Nach dem Promptwechsel bietet der Controller dem Modell nur noch `suche_wissen` als Werkzeug an.
Die Suche zerlegt Suchbegriffe in Wörter mit mindestens drei Zeichen und durchsucht freigegebene
Wissensquellen nach Stichwortvorkommen. Titel zählen dreifach; zurück kommen höchstens fünf
Treffer mit Titel und gekürztem Text. Bei einem Ergebnis, das mit „Keine Treffer“ beginnt, legt
der Controller für eine nichtleere letzte Nutzerfrage ein Dashboard-To-do an.

Ein **bestätigter Termin** gilt für den Controller auch dann als Hinweis auf eine abgeschlossene
Umfrage, wenn der MCP-Zustand nicht mehr vorhanden ist. Der nächste bestätigte Termin in der
Zukunft wird gegebenenfalls in Berliner Zeit in den Beratungs-Prompt aufgenommen; das Modell
soll dann keinen weiteren Termin anbieten. Ein bestätigter Termin allein stellt die verlorenen
Umfrageantworten aber nicht wieder her.

## 5. Streaming, Protokolle und Betriebsgrenzen

- **Antworten:** `/api/ki/chat` liefert JSON mit `reply`. `/api/ki/chat/stream` liefert
  Server-Sent Events (`delta`, `done`, bei Fehlern `error`) und die ID im Header `X-Chat-Id`.
  Im MCP-Modus kann `done` den endgültigen Text und die Zusammenfassung enthalten. Modelltext
  kann bereits als `delta` ausgegeben werden, bevor die endgültige Antwort um die aktuelle
  Frage ergänzt wird; das Frontend übernimmt daher den endgültigen Text aus `done`.
- **Denkblöcke:** Der Controller filtert `<think>...</think>` aus der sichtbaren Modellantwort.
  Ein unvollständiger Denkblock im Stream führt zu einem Fehler.
- **Sprache:** `/api/ki/audio/transcriptions` leitet eine nichtleere Audiodatei bis 20 MiB zur
  deutschen Transkription an den KI-Server weiter. `/api/ki/audio/speech` leitet Text zur
  Sprachausgabe weiter und streamt die Audiodaten. Die Audio-Endpunkte ändern den
  Umfragefortschritt nicht selbst.
- **Protokoll:** Die letzte Nachricht wird mit Status `LAEUFT` gespeichert, bei Erfolg mit
  Antwort und `ABGESCHLOSSEN`, bei Fehlern mit `FEHLER`. Abgeschlossene Einträge können als
  Verlauf geladen werden. Ein geplanter Prozess löscht stündlich Einträge, die mindestens sieben
  Tage alt sind. Der Modell-Request mit Nachrichten wird außerdem auf INFO-Ebene protokolliert;
  die Aufbewahrung dieser Anwendungslogs ist davon getrennt.
- **Umfragezustand:** Der Requirements-Service hält Fortschritt und Antworten nur im
  Arbeitsspeicher. Ein Neustart verliert sie; ein stündlicher Bereinigungslauf entfernt
  Fortschritte, die seit 24 Stunden nicht aktualisiert wurden. Chatprotokoll und MCP-Zustand
  sind daher nicht dasselbe.
- **Rate-Limit und KI-Zugriff:** Für die Aufrufe, die `limit` ausführen, gilt pro Remote-IP ein
  Token-Bucket mit 30 Tokens und einer Auffüllrate von 30 pro Minute. Bei Überschreitung kommt
  HTTP 429 mit `Retry-After`. Der direkte Auswahl-Schnellpfad umgeht `createBody` und damit
  dessen Rate-Limit- und API-Key-Prüfung; für Modell- und Audioanfragen muss der API-Key
  konfiguriert sein.
- **MCP deaktiviert:** Das Gateway wird nur mit `app.ki.requirements-mcp.enabled=true`
  eingerichtet. Ohne Gateway verwenden die Chat-Endpunkte einen Legacy-Systemprompt mit vier
  Themen statt der sechs MCP-Schritte und ohne Wissenssuche. Die reguläre Begrüßung für ein
  neues, nicht bestätigtes Gespräch ruft allerdings weiterhin MCP auf und liefert ohne Gateway
  HTTP 503; der Legacy-Chatpfad bedeutet daher nicht, dass der normale Startablauf ohne MCP
  vollständig funktioniert.

[Zurück zur Architekturübersicht](../README.md#6-laufzeitsicht)
