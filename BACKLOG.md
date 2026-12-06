# Backlog – Home Assistant Floor Plan Plugin

Product Owner: Julian · Koordinator: Hauptsitzung · Team: `.claude/agents/`
Status: `offen` · `läuft` · `Review` · `fertig` · `blockiert`

## Sprint 1 – „Es läuft wieder“ (gestartet 06.12.2026)
**Ziel:** Julian öffnet eine Kopie seines WG-Grundrisses, das Plugin startet ohne Fehler, erkennt die Entities,
rendert und schreibt ein `floorplan.yaml`, das in Home Assistant angezeigt wird. Fehler sind ab jetzt
automatisch prüfbar (`make check`) statt nur per Hand.

| # | Aufgabe | Rolle | Status |
|---|---|---|---|
| S1-1 | Symptome von Julian sammeln: was genau geht nicht (Plugin startet nicht / Fehlermeldung / kein Render / YAML falsch / HA zeigt nichts), mit welcher Datei, welche Plugin-Version | Koordinator + Julian | **Ursache gefunden (06.12.):** `make test` startete SH3D mit dem `java` aus dem VS-Code-Terminal = **Java 27** → SH3D 7.5 stürzt selbst ab (NPE in `SwingTools.updateComponentDefaults`, vor dem Plugin). Fix: `make test` wählt Java ≤ 21. Mit Java 21 selbst geprüft: Grundriss öffnet, Plugin-Dialog öffnet ohne Fehler |
| S1-2 | Smoke-Test ohne GUI: `make check` lädt eine Kopie einer .sh3d, erzeugt `Controller`, listet Entities, erzeugt Entity-YAML ohne Rendern; Exception = rot | qa-tester (+ plugin-entwickler) | **fertig** (in c5de26b). WG-Kopie: lädt fehlerfrei, 59 Entities (10 Licht, 49 andere), 22 Renders, YAML gültig (60 Elemente). Laden, Entity-Erkennung und YAML sind also nicht die Ursache → GUI, Rendern, Dateien schreiben, HA-Anbindung prüfen |
| S1-2a | `device.sensorBad` fehlt still im YAML (kein `selectedEntities` gespeichert, `buildYaml` liefert `""`): Hinweis im Baum/Dialog oder Auswahl wird von der GUI nicht gespeichert? | plugin-entwickler + gui-entwickler | **fertig.** Ursache: in HA gibt es kein Gerät `sensorBad` → „Load from HA“ findet nichts, Speichern funktioniert. Neu: YAML-Kommentar statt still nichts, Baum-Marker „⚠ no entities selected“, klarere Meldung, Smoke-Test. **Julian:** welches HA-Gerät ist gemeint (z. B. `GrossesBad_TempHumid`)? |
| S1-2b | Titel der Zusatzzeilen (`additionalEntities`) ist die rohe Entity-ID | ha-experte + plugin-entwickler | offen |
| S1-2c | Makefile: `clean` entfernt `build-test/` nicht; letzte Zeile `.PHONY:=…` ist eine Variable, kein `.PHONY`-Ziel | plugin-entwickler | **fertig** (06.12.) |
| S1-2d | WG-Datei: Möbelname `sensor.balkon_klein_solar_leistungO` (Tippfehler?); verwaiste Settings zu umbenannten Möbeln | Julian | offen |
| S1-3 | Regressionssuche: offene Änderungen im Arbeitsbaum + Commits seit `before-device-groups` (Device-Groups, Calendar, Todo, Climate, Settings-Bereinigung) | code-reviewer | **fertig**: nichts Blockierendes; baut auch gegen System-SH3D 7.2; alle UI-Schlüssel vorhanden; Settings-Bereinigung verlustfrei. Befunde → R-1 bis R-8 |
| R-1 | **Render-Fingerprint verhindert Fortsetzen:** `useExistingRenders` wird bei abweichendem Fingerprint abgeschaltet, gespeichert wird er erst nach komplett erfolgreichem Lauf → nach Abbruch/Fehler startet jeder Lauf wieder bei null („wird nie fertig“). `Controller.java` render()/computeRenderFingerprint (2d6b00e) | plugin-entwickler | **fertig** (Review: commitbar; Review-Punkte 1+2 eingebaut: gleiche Uhr für Bild und Marker, unlesbarer Marker fällt nicht auf alten Schlüssel zurück). Marker `.render-fingerprint` neben den Bildern; Bilder älter als der Marker gelten als veraltet → Abbruch setzt fort; alter Settings-Schlüssel wird nur noch zur einmaligen Übernahme gelesen. Offen: Panel-Text „Reusing existing renders…“ auch bei ausgeschalteter Checkbox; `sensitivity` nicht im Fingerprint |
| R-1a | Übernahme des alten Schlüssels `lastRenderFingerprint` ist projektweit, nicht je Ordner: neuer/anderer Ausgabeordner mit fremden Bildern + gleicher Fingerprint → alles übernommen und `reuseOlderImages=true` fest eingetragen. Nur übernehmen, wenn Ausgabeordner = gespeicherter `outputDirectoryName`. Achtung Rollback auf v0.15.x: alter Schlüssel ist eingefroren | plugin-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`). Neuer Schlüssel `lastRenderFingerprintOutputDirectory` |
| R-1b | Fingerprint ohne Renderer, Qualität, `sensitivity` und Änderungen am Home selbst (Wände, Möbel, Texturen) → diese Änderungen rendern nicht neu | plugin-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`). Fingerprint + Renderer, Qualität, Objektiv, Home-Inhalts-Hash; `sensitivity` in eigenem floorplan/-Fingerprint (nur Zusammensetzen neu) |
| R-1c | Halb geschriebenes Bild nach Abbruch wird wiederverwendet → in Temp-Datei schreiben + `Files.move(ATOMIC_MOVE)`; Panel-Text „Reusing existing renders…“ auch bei ausgeschalteter Checkbox | plugin-entwickler + gui-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`). Bilder über `.part` + atomisches Umbenennen; `floorplan.yaml` bewusst direkt (Symlink/Bind-Mount), jetzt UTF-8 |
| R-2 | IndexOutOfBounds in `Entity.buildYaml`, wenn Attribut mit `\|` beginnt und Additional entities gesetzt sind → Render bricht ohne `floorplan.yaml` ab (`Entity.java` ~644) | plugin-entwickler | **fertig** (`primaryAttributeLine()`; auch Einzel-Label schrieb `attribute: \|…` = kaputtes YAML) |
| R-3 | „Login expired“ auch wenn HA nur nicht erreichbar ist (`Controller.isHaApiTokenValid` → jede IOException = false; `Panel` setTokenStatusExpired): drei Zustände OK / UNAUTHORIZED (401/403) / UNREACHABLE | plugin-entwickler + gui-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`) |
| R-4 | Nach „Reset to defaults“ alle Felder sichtbar: `EntityOptionsPanel.refreshFromEntity` ruft `showHideComponents()` nicht auf | gui-entwickler | **fertig** |
| R-5 | Jeder Fetch lädt zusätzlich Geräte über `/api/template` (bis 30 s) und zeigt jedes Mal eine Warnung → nur einmal/als Text | plugin-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`). Status als Tooltip am Entity-Zähler |
| R-6 | Nach OAuth-Login steht der neue Token nicht im Token-Feld (`Panel`) | gui-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`) |
| R-7 | `canBeClosed()` nutzt beim Öffnen gemerkte Transformationen → live abfragen | plugin-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`) |
| R-8 | `Settings.getInteger/getLong/getFloat`: kaputter Wert → NumberFormatException verhindert Öffnen des Dialogs (alt, keine Regression) → Rückfall auf Default | plugin-entwickler | **fertig** (06.12., Live-Test offen: `docs/livetest-fixes-2026-12-06.md`). Auch Controller-Enums über `Settings.getEnum` |
| R-9 | Review 06.12.: Fingerprint hasht 2D-Labels/Polylinien (unnötige Neu-Renders); Wandausschnitt-Eigenschaften von Türen/Fenstern fehlen | plugin-entwickler | offen |
| R-10 | Einmalige Übergangsphase: erster Lauf nach Update übernimmt alten Fingerprint/Marker, auch wenn Renderer/Qualität/Home seitdem geändert. Entscheidung Julian: so lassen (Hinweis in Release-Notes) oder einmal alles neu rendern | Julian | offen (Entscheidung) |
| R-11 | Geräte in derselben Dialog-Sitzung nicht neu ladbar (nur nach URL/Token-Änderung oder neuem Öffnen); evtl. Button „Reload devices“ | gui-entwickler | offen |
| R-12 | `setHaApiToken` läuft beim OAuth-Login im Hintergrund-Thread (`home.setProperty` außerhalb EDT, alt); Projekt wird bei alten Projekten beim Öffnen einmal als geändert markiert (R-1a, gewollt) | plugin-entwickler | offen |
| K-5 | Weitere fest codierte UI-Texte in Panel (Zähler „N entities, M devices“, „Last fetch:“, Token-Tooltip, HTTPS-Hinweis) und `getDeviceFetchStatus()` → Properties | gui-entwickler | offen |
| S1-4 | Befunde aus S1-1 bis S1-3 beheben, je Befund eigene Zeile hier | plugin-entwickler / gui-entwickler | offen |
| S1-5 | Erzeugtes `floorplan.yaml` gegen HA-Doku prüfen | ha-experte | offen |
| S1-6 | Live-Test: `make test`, Kopie der WG-Datei, Klick-Anleitung aus S1-4 durchgehen, YAML in HA einfügen | Koordinator + Julian | offen |

## Türen/Fenster auf/zu (Übergabe aus Sitzung „SweetWG-3D Tür Öffnungswinkel“, 06.12.)
Stand: c5de26b (nicht gepusht). Ursache: Das Plugin schließt Türen für „zu“, indem es die Modell-Transformationen entfernt.
Modelle ohne Transformation oder offen gebaute Modelle (`eTeks#openDoor`) ergeben gleiche Bilder für auf/zu.
Neu: `Entity.canBeClosed()`, orange Warnung im Optionsdialog, „⚠ can't be closed“ im Baum, README korrigiert.

| # | Aufgabe | Rolle | Status |
|---|---|---|---|
| T-1 | Live: erscheint die Warnung in SH3D (`make test`)? | Koordinator + Julian | offen |
| T-2 | Nach Julians nächstem Render: unterscheiden sich `…/binary_sensor.reed_julian_zimmertuer_contact-{open,closed}/` (floorplan + renders, unter `home_assistant_configuration/www/floorplan/sweetWg3D/Tuntenballansicht/`)? Vorher MD5-gleich | Koordinator | offen |
| T-3 | Weitere Sensor-Türen sind „Geöffnete Tür“ (`eTeks#openDoor`) und müssen per Hand in SH3D durch „Tür“ ersetzt und geöffnet werden: reed_lars_zimmertuer, romina_zimmertuer, reedkontakt_kleines_bad, reed_kontakt_balkontuer_julian, reed_lars_balkontuer, reed_romina_balkontuer, reed_kammer_zimmetuer, reedkontakt_balkontuer_wohnnzimmer; Wohnungstür (Scopia#door) öffnen; Scopia#window_2x1_with_sliders prüfen. Klick-Anleitung dazu | qa-tester (Anleitung) + Julian | **Anleitung fertig:** `docs/anleitung-tueren-auf-zu.md` (Namen enden auf `_contact`, neue X/Y je Tür berechnet, deutsche Menünamen aus SH3D 7.5). Ausführen: Julian, erst nach T-7-Entscheidung |
| T-4 | Alte SH3D-Instanz (Systempaket) mit `wg_floorplan.sh3d` (ohne _new) ohne Speichern schließen | Julian | offen |
| T-5 | Julian: „Kartensymbol vorne dran“ = 🗺️ vor den Namen der Chat-Sitzung (geklärt 06.12.; Umbenennen per `/rename` durch Julian) | Julian | geklärt |
| T-7 | **Renderaufwand explodiert:** Türen/Fenster mit Bedingung werden in allen Kombinationen gerendert (`Scenes.getEntitiesCombinations`): 9 Türen = 512 Szenen ≈ 11 000 Bilder; ab ~3 Türen werden Ordnernamen zu MD5-Hashes. Entscheidung Julian: (a) nur wenige Türen mit Bedingung, oder (b) Umbau: jede Tür einzeln als Overlay rendern (wie Lichter im CSS-Modus) → linear statt 2^n | architekt/plugin-entwickler + Julian | offen (Entscheidung) |
| T-8 | Katalognamen in Hinweistext (`openFurnitureNotClosableWarning`) und README falsch: deutsch „Vordertür“/„Abgerundete Tür“; „Sliding doors“ ist eine Schranktür | doku-ux | **fertig** (06.12.): Sliding doors ist laut Katalog eine Schranktür (`doorOrWindow=false`) |
| T-9 | Sensor-Fenster ohne Transformation (reed_romina_fenster, reed_grosses_bad_fenster, reed_lars_fenster, reed_kuehli_*) → mit Bedingung gleiche Bilder; installiertes Plugin ist noch der Build ohne Warnung (T-1 braucht `make test`) | Julian / Koordinator | offen |
| T-6 | c5de26b nach origin pushen; Docker Desktop (Kontext desktop-linux liefert 500) reparieren | Koordinator, nur wenn Julian will | offen |

## Bekannte Kleinigkeiten
| # | Aufgabe | Rolle | Status |
|---|---|---|---|
| K-1 | Panel.java: Variable `labelAlignment` ungenutzt, Methode `enabledDomains()` nirgends aufgerufen | gui-entwickler | **fertig** (06.12.) |
| K-3 | Einzel-Label mit `sensor.other\|attr` (fremde Entity) wird roh als `attribute: sensor.other\|attr` geschrieben (gültiges YAML, in HA falsch); `\|attr`-Tokens in Additional/Selected entities werden still verworfen | plugin-entwickler | offen |
| K-4 | Plugin-Dateiname kommt aus `git describe` mit altem Tag `before-device-groups` → neues Versions-Tag setzen | Koordinator + Julian | offen |
| K-2 | VS Code: Eclipse-Projektdateien (`.project`/`.classpath`, lokal, per `.git/info/exclude` ausgeschlossen) | Koordinator | fertig |

## Erledigt
_(noch nichts in dieser Arbeitsweise)_
