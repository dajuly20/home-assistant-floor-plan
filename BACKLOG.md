# Backlog – Home Assistant Floor Plan Plugin

Product Owner: Julian · Koordinator: Hauptsitzung · Team: `.claude/agents/`
Status: `offen` · `läuft` · `Review` · `fertig` · `blockiert`

## Sprint 1 – „Es läuft wieder“ (gestartet 06.12.2026)
**Ziel:** Julian öffnet eine Kopie seines WG-Grundrisses, das Plugin startet ohne Fehler, erkennt die Entities,
rendert und schreibt ein `floorplan.yaml`, das in Home Assistant angezeigt wird. Fehler sind ab jetzt
automatisch prüfbar (`make check`) statt nur per Hand.

| # | Aufgabe | Rolle | Status |
|---|---|---|---|
| S1-1 | Symptome von Julian sammeln: was genau geht nicht (Plugin startet nicht / Fehlermeldung / kein Render / YAML falsch / HA zeigt nichts), mit welcher Datei, welche Plugin-Version | Koordinator + Julian | offen |
| S1-2 | Smoke-Test ohne GUI: `make check` lädt eine Kopie einer .sh3d, erzeugt `Controller`, listet Entities, erzeugt Entity-YAML ohne Rendern; Exception = rot | qa-tester (+ plugin-entwickler) | offen |
| S1-3 | Regressionssuche: offene Änderungen im Arbeitsbaum + Commits seit `before-device-groups` (Device-Groups, Calendar, Todo, Climate, Settings-Bereinigung) | code-reviewer | offen |
| S1-4 | Befunde aus S1-1 bis S1-3 beheben, je Befund eigene Zeile hier | plugin-entwickler / gui-entwickler | offen |
| S1-5 | Erzeugtes `floorplan.yaml` gegen HA-Doku prüfen | ha-experte | offen |
| S1-6 | Live-Test: `make test`, Kopie der WG-Datei, Klick-Anleitung aus S1-4 durchgehen, YAML in HA einfügen | Koordinator + Julian | offen |

## Bekannte Kleinigkeiten
| # | Aufgabe | Rolle | Status |
|---|---|---|---|
| K-1 | Panel.java: Variable `labelAlignment` ungenutzt, Methode `enabledDomains()` nirgends aufgerufen | gui-entwickler | offen |
| K-2 | VS Code: Eclipse-Projektdateien (`.project`/`.classpath`, lokal, per `.git/info/exclude` ausgeschlossen) | Koordinator | fertig |

## Erledigt
_(noch nichts in dieser Arbeitsweise)_
