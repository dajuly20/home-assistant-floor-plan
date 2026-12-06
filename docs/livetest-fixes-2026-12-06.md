# Live-Test: Fixes vom 06.12.2026 (R-1a/b/c, R-3, R-5, R-6, R-7, R-8, T-8)

Vorbereitung: `make test` (installiert das Plugin und startet SH3D mit Java ≤ 21).
**Nur mit einer Kopie** der WG-Datei arbeiten, z. B. `cp ../SweetWrongVersionWG/wg_floorplan_new.sh3d /tmp/wg_test.sh3d`.
Dann: Datei → Öffnen → Kopie, Werkzeuge/Tools → Home Assistant Floor Plan.

## R-3 Verbindungsstatus (drei Zustände)
1. HA-URL auf `http://127.0.0.1:9` stellen, „Fetch entities“ klicken.
   → kurz „Checking...“, dann **orange** „Home Assistant not reachable – check the URL / network“ (nicht rot, kein „Login expired“). Fehlerdialog kommt zusätzlich.
2. Richtige URL, im Token ein Zeichen ändern, „Fetch entities“.
   → Fehlerdialog HTTP 401, dann **rot** „Login expired – please log in again“.
3. Richtigen Token zurück, „Fetch entities“. → **grün** „Connected“. Dialog schließen/öffnen: kurz „Checking...“, dann „Connected“.

## R-6 Token nach Login im Feld
1. URL mit `http://`, Token-Feld leeren → „Not logged in“.
2. „Login to HA“, im Browser anmelden. → Token-Feld gefüllt (Punkte), grün „Connected“, Entities werden geladen.
3. Dialog schließen und neu öffnen → Token steht noch drin.

## R-5 Geräteliste nur einmal laden
1. Zweimal „Fetch entities“. → Eine Gerätewarnung höchstens beim 1. Mal; der 2. Fetch ist deutlich schneller.
2. Maus über „N entities, M devices“. → Tooltip „… devices (loaded)“, nach dem 2. Fetch „(cached this session)“.

## R-1 Render-Wiederverwendung
1. „Use existing renders?“ **aus** → Start. → Render-Fenster: „Rendering all images (“Use existing renders” is off)“. Nach ein paar Bildern **Stop**.
2. Checkbox **an** → Start. → Fertige Bilder werden übernommen, es geht beim Abbruchpunkt weiter. Im Ausgabeordner keine `.part`-Dateien unter fertigen Namen.
3. Ohne Änderung nochmal Start. → „Reusing existing renders …“, sehr schnell fertig.
4. Nur „Sensitivity“ ändern → Start. → `renders/` bleibt, nur `floorplan/` wird neu berechnet (schnell).
5. In SH3D eine Möbelfarbe/Wand ändern → Start. → „Re-rendering images (render settings or the home changed …)“.
6. Ist `floorplan.yaml` bei dir ein Symlink/Bind-Mount: nach dem Lauf in HA prüfen, dass das neue YAML ankommt.

## R-7 Türen auf/zu
1. Tür mit Bedingung rendern. → In den „closed“-Bildern ist die Tür zu, in „open“ offen.
2. Nach dem Render (auch nach Stop): Türen stehen in SH3D wieder wie vorher.
3. Warnung „⚠ can't be closed“ (Baum/Optionsdialog) bei „Geöffnete Tür“; Hinweistext nennt jetzt die richtigen Katalognamen (T-8).

## R-8 kaputte Einstellungen
Nicht per Klick testbar (nur mit manipulierter Datei); vom Smoke-Test abgedeckt. Dialog muss wie immer aufgehen.
