# Klick-Anleitung: Sensor-Türen auf/zu rendern (BACKLOG T-1, T-3)

Stand 06.12.2026, Plugin-Stand c5de26b, Sweet Home 3D 7.x auf Deutsch, Einheit cm.

**Warum das nötig ist:** Das Plugin rendert „offen“ genau so, wie die Tür in SH3D steht. Für „zu“
nimmt es die Öffnung des Türblatts wieder heraus (es entfernt die Modell-Transformationen). Daraus folgt:

- Die Tür muss ein Modell **mit beweglichem Blatt** sein, das im Katalog **geschlossen** ist:
  „Tür“ (`eTeks#door`), „Vordertür“ (`eTeks#frontDoor`), „Abgerundete Tür“ (`eTeks#roundedDoor`),
  für Balkontüren auch „Französisches Fenster“ (`eTeks#frenchWindow85x200`).
- **Nicht** „Geöffnete Tür“ (`eTeks#openDoor`). Die ist als offenes Modell gebaut, ihr „zu“ sieht auch offen aus.
- Das Blatt muss in SH3D **offen gestellt** sein (Dialog „Öffnungen ändern...“). Sonst gibt es nichts zum Herausnehmen.

> Hinweis: Im deutschen Katalog heißt „Front door“ **Vordertür** (nicht „Haustür“) und „Rounded door“
> **Abgerundete Tür**. „Schiebetür“ (`eTeks#slidingDoors`) liegt unter *Schlafzimmer*. Das ist eine
> Schranktür und keine Tür, die eine Wand ausschneidet (im Katalog kein Tür/Fenster-Objekt). Für Zimmertüren
> nicht verwenden. Ohne bewegliche Teile und darum auch nicht geeignet: „Türrahmen“, „Garagentor“,
> „Fenster (nicht zu öffnen)“.

---

## Teil A: Vorbereitung

1. **Alte SH3D-Instanz schließen (T-4).** Gerade läuft ein Sweet Home 3D aus dem Systempaket (7.2) mit
   `wg_floorplan.sh3d` (**ohne** `_new`). In diesem Fenster *Datei → Schließen*. Bei der Frage
   „Wollen Sie die Änderungen an … speichern?“ auf **„Nicht Speichern“** klicken.
   *Erwartung:* Das Fenster geht zu, `wg_floorplan.sh3d` behält Datum und Größe (5. Okt., 39031873 Bytes).
2. **Sicherungskopie** der Datei anlegen, an der du arbeitest (im Terminal):
   ```bash
   cp -p ~/docker-less-GitProjects/SweetWrongVersionWG/wg_floorplan_new.sh3d \
         ~/docker-less-GitProjects/SweetWrongVersionWG/wg_floorplan_new.sh3d.backup-$(date +%Y%m%d-%H%M%S)
   ls -la ~/docker-less-GitProjects/SweetWrongVersionWG/ | grep _new
   ```
   *Erwartung:* Die Kopie hat dieselbe Größe wie das Original (Stand 05.12. 19:51: 37236880 Bytes).
3. SH3D mit dem aktuellen Plugin starten (Koordinator: `make test`, Plugin-Stand c5de26b, denn das
   installierte `…before-device-groups-10-gc2af9fa.sh3p` hat die Warnung noch nicht). Dann
   **nur** `wg_floorplan_new.sh3d` öffnen.
   *Erwartung:* Ein einziges SH3D-Fenster mit dem Titel `wg_floorplan_new.sh3d`.
4. In der Möbelliste die Spalte mit der Katalog-ID einschalten: *Mobiliar → Spalten anzeigen → Referenz*.
   *Erwartung:* Neue Spalte „Referenz“. Die Sensor-Türen zeigen dort `eTeks#openDoor`.

## Teil B: Warnung im Plugin prüfen (T-1)

1. Menü **Tools → Home Assistant Floor Plan** öffnen.
2. Im Baum „Detected SH3D entities:“ auf `binary_sensor.reed_lars_zimmertuer_contact` doppelklicken.
3. Im Optionsdialog bei **„Open door/window:“** den Eintrag **„State is...“** wählen und ins Feld daneben `on` eintragen.
   *Erwartung:* Sofort erscheint ein **oranger Hinweis**:
   „⚠ This door/window can't be closed for rendering, so the open and closed images will be identical. …“
4. Mit OK schließen.
   *Erwartung:* Im Baum steht jetzt `binary_sensor.reed_lars_zimmertuer_contact [Open by state, ⚠ can't be closed]`.
5. Gegenprobe: `binary_sensor.reed_julian_zimmertuer_contact` ist schon eine „Tür“ mit geöffnetem Blatt.
   *Erwartung:* Im Baum steht nur `[Open by state]` **ohne** ⚠, im Dialog erscheint kein oranger Hinweis.
6. Das Plugin-Fenster schließen. Das Plugin liest die Möbel nur beim Öffnen ein. Darum Teil C bei
   geschlossenem Plugin machen und das Plugin danach neu öffnen.

Ergebnis an den Koordinator melden (Hinweis da / nicht da, Text im Baum).

## Teil C: Je Tür „Geöffnete Tür“ durch „Tür“ ersetzen (T-3)

Der Name ist die Entity-ID **und** der Schlüssel für die Plugin-Einstellungen dieser Tür. Er muss
**zeichengenau** gleich bleiben, inklusive `binary_sensor.` vorne und `_contact` hinten.

Die Zielwerte stehen in der Tabelle in Teil D. Sie sind aus einer Kopie der Datei ausgelesen. Die neue
X/Y-Position ist so berechnet, dass der Türrahmen genau auf derselben Wand sitzt wie bisher. Die
„Geöffnete Tür“ ist 68 cm tief, die geschlossene „Tür“ nur 14,5 cm, darum liegt der Mittelpunkt woanders.

Für **jede** Tür aus Tabelle D1:

1. **Alte Tür ansehen.** In der Möbelliste die Zeile mit dem Namen anklicken und doppelklicken
   (oder *Mobiliar → Ändern...*). Im Dialog „Mobiliar ändern“ die Werte mit der Tabelle vergleichen:
   Name, X, Y, Winkel (°), Breite, Tiefe, Höhe, Höhe über Boden, „Form spiegeln“.
   *Erwartung:* Es passt zur Tabelle (Spalte „alt“). Weicht etwas ab, die abweichenden Werte notieren und
   den Koordinator fragen, bevor du weitermachst. Dialog mit **Abbrechen** schließen.
2. **Neue Tür einfügen.** Im Katalog oben bei „Suche:“ `Tür` eingeben, dann unter *Türen und Fenster*
   **„Tür“** auswählen (nicht „Geöffnete Tür“). Dann *Mobiliar → Zur Wohnung hinzufügen*.
   *Erwartung:* Eine neue „Tür“ ist im Plan und in der Möbelliste markiert, Referenz `eTeks#door`.
3. **Werte setzen.** Mit der neuen Tür markiert *Mobiliar → Ändern...* öffnen und im Dialog „Mobiliar ändern“ eintragen:
   - **Name:** exakt der Name aus der Tabelle. Am besten aus dieser Datei kopieren und einfügen.
   - **X (cm)** / **Y (cm):** Werte aus Spalte „neu X / neu Y“
   - **Winkel (°):** wie bei der alten Tür
   - **Höhe über Boden (cm):** `0`
   - Breite 91,5 / Höhe 208,5 bleiben (Katalogwerte, gleich wie bei der alten Tür). **Tiefe bleibt 14,5**,
     nicht die 68 der alten Tür übernehmen.
   - **„Form spiegeln“:** aus, wie bei der alten Tür
   - Mit OK übernehmen.
   *Erwartung:* Im Plan sitzt der Rahmen der neuen Tür genau im Rahmen der alten Tür in der Wand.
4. **Türblatt öffnen.** Neue Tür markiert lassen, *Mobiliar → Ändern...* und dann den Knopf
   **„Öffnungen ändern...“** klicken. Es öffnet sich der Dialog **„Deformation ändern“**.
   - Mit *Draufsicht* (oder *Vorderansicht*) eine gute Ansicht wählen.
   - Das **Türblatt mit der Maus greifen und aufziehen**, auf etwa 70–90°. Zieht man am Hintergrund
     statt am Blatt, dreht sich nur die Ansicht.
   - Bietet „Vordefinierte Formen:“ eine passende Öffnung an, kann man die auch dort auswählen.
   - „Form zurücksetzen“ macht das Blatt wieder zu, falls etwas schiefgeht.
   - OK, dann im Dialog „Mobiliar ändern“ nochmal OK.
   *Erwartung:* Im Plan und in der 3D-Ansicht steht das Blatt offen und schwingt zur **selben Seite** auf
   wie bei der alten „Geöffneten Tür“. Im Dialog „Mobiliar ändern“ haben sich danach **Tiefe und X/Y von
   selbst geändert** (SH3D vergrößert den Rahmen um das offene Blatt, z. B. Tiefe ca. 80). Das ist
   richtig, nicht zurückstellen. Öffnet das Blatt zur falschen Seite: „Form spiegeln“ an der neuen Tür
   umschalten oder den Winkel um 180° ändern und dann X/Y prüfen. Im Zweifel den Koordinator fragen.
5. **Alte Tür löschen.** In der Möbelliste die Zeile mit demselben Namen und Referenz
   **`eTeks#openDoor`** markieren, dann *Bearbeiten → Löschen*.
   *Erwartung:* Von diesem Namen gibt es genau **eine** Zeile, Referenz `eTeks#door`. Die Wand hat weiter
   ein Türloch.
6. **Zwischenspeichern** mit *Datei → Speichern* (ins `_new`, nie über `wg_floorplan.sh3d`).

**Wohnungstür (`Scopia#door`)**: nicht ersetzen, nur öffnen. Das Modell hat ein bewegliches Blatt.
Schritte 4 und 6 machen und das Blatt in die Richtung öffnen, in die die echte Tür aufgeht.

**Danach im Plugin die Bedingung setzen:**

7. Plugin neu öffnen (*Tools → Home Assistant Floor Plan*). Doppelklick auf die Tür im Baum, dann bei
   **„Open door/window:“** den Eintrag **„State is...“** wählen und `on` eintragen. Ein Reed-Kontakt
   (`binary_sensor`, Gerätetyp *door*/*window*) meldet `on` = **offen**. Hier den rohen Zustand `on`
   eintragen, nicht das übersetzte „Offen“. Dann OK.
   *Erwartung:* Kein oranger Hinweis im Dialog. Im Baum steht `[Open by state]` **ohne** „⚠ can't be closed“.

> **Wichtig, Renderzeit:** Jede Tür mit „State is...“ **verdoppelt** die Zahl der Bilder. Das Plugin
> rendert alle Kombinationen aller Türen. Heute sind es pro Szene etwa 22 Bilder (Basis + Lichter).
> 1 Tür = 2 Szenen, 2 Türen = 4, 3 Türen = 8 … **9 Türen = 512 Szenen ≈ 11 000 Bilder.**
> Empfehlung: Die Türen in SH3D ruhig alle umbauen (mit „Always“ werden sie einfach offen gerendert wie
> heute). Die Bedingung „State is... on“ aber erst für **eine** neue Tür zusätzlich zu Julians Zimmertür
> setzen, rendern, prüfen (Teil E) und dann mit dem Koordinator entscheiden, wie viele dazukommen.
> Ab etwa 3 Türen werden die Ordnernamen länger als 128 Zeichen. Das Plugin ersetzt sie dann durch einen
> MD5-Hash, die Ordner sind also nicht mehr am Namen zu erkennen.

## Teil D: Liste der Türen

Ausgelesen aus einer Kopie von `wg_floorplan_new.sh3d` (Stand 05.12. 19:51). Die Datei hat keine Ebenen
(„Niveau“ ist leer). Bei allen Türen: Höhe über Boden 0, „Form spiegeln“ aus, sichtbar.

### D1: Ersetzen durch „Tür“ (`eTeks#openDoor`, 91,5 × 68 × 208,5, keine Transformation)

| # | Name (exakt) | alt X / Y | Winkel | neu X / Y (Tür, zu, Tiefe 14,5) | Bedingung heute |
|---|---|---|---|---|---|
| 1 | `binary_sensor.reed_lars_zimmertuer_contact` | 1335,0 / 690,8 | 90 | **1361,8 / 690,8** | keine (Always) |
| 2 | `binary_sensor.romina_zimmertuer_contact` | 1335,0 / 853,2 | 90 | **1361,8 / 853,2** | keine |
| 3 | `binary_sensor.reedkontakt_kleines_bad_contact` | 1486,9 / 606,8 | 180 | **1486,9 / 633,6** | Always |
| 4 | `binary_sensor.reed_kontakt_balkontuer_julian_contact` | 1929,0 / 677,9 | 90 | **1955,8 / 677,9** | Always |
| 5 | `binary_sensor.reed_lars_balkontuer_contact` | 1062,5 / 676,3 | 270 | **1035,8 / 676,3** | keine |
| 6 | `binary_sensor.reed_romina_balkontuer_contact` | 949,9 / 824,3 | 0 | **949,9 / 797,6** | keine |
| 7 | `binary_sensor.reed_kammer_zimmetuer_contact` | 1478,3 / 1482,9 | 0 | **1478,3 / 1456,1** | keine |
| 8 | `binary_sensor.reedkontakt_balkontuer_wohnnzimmer_contact` | 1868,6 / 1099,8 | 45 | **1887,6 / 1080,9** | Always |

Die Tippfehler in den Namen sind so in HA: `zimmetuer`, `wohnnzimmer`, `romina_…` ohne `reed_`. Nicht „korrigieren“.

### D2: Nur öffnen bzw. prüfen

| Name | Referenz | Position / Winkel | Beweglich? | Handlung |
|---|---|---|---|---|
| `binary_sensor.reed_wohnungstuere_contact` | `Scopia#door` | 1718,5 / 1542,1, 225° | ja, Scharnier | Blatt öffnen (C4), dann „State is... on“ |
| `binary_sensor.reed_julian_zimmertuer_contact` | `eTeks#door` | 1628,6 / 695,7, 270,1° | ja, **schon geöffnet** | nichts. Bedingung ist schon „State is... on“ |
| `binary_sensor.reed_minibalkon_contact` | `Scopia#window_2x1_with_sliders` | 894,1 / 1255,7, 90° | ja, 2 Schiebeflügel | heute nicht verschoben. Wenn auf/zu gewünscht: „Öffnungen ändern...“, einen Flügel aufschieben, „State is... on“ |
| `binary_sensor.reed_keuche_fenster_contact` | `Scopia#window_2x1_with_sliders` | 894,1 / 1443,7, 270° | ja, 2 Schiebeflügel | wie oben |
| 3 × `Schiebefenster` (ohne Entity-Name) | `Scopia#window_2x1_with_sliders` | – | ja | nichts, keine Entity |
| `Geöffnete Tür` (ohne Entity-Name) | `eTeks#openDoor` | 1942,3 / 1250,3, 315° | – | nichts, keine Entity |

## Teil E: Speichern, rendern, prüfen

1. *Datei → Speichern*.
   *Erwartung:* Kein Fehler. Die Datei `wg_floorplan_new.sh3d` hat ein neues Datum.
2. Plugin öffnen, im Baum prüfen, dass bei keiner Tür mit „Open by state“ ein „⚠ can't be closed“
   steht. Dann **Start** klicken.
   *Erwartung:* Am Ende „Finished rendering floor plan“.
3. Im Terminal prüfen, dass sich die Bilder „offen“ und „zu“ unterscheiden (liest nur, ändert nichts):
   ```bash
   cd ~/docker-less-GitProjects/home_assistant_configuration/www/floorplan/sweetWg3D/Tuntenballansicht
   # a) eine bestimmte Tür (solange höchstens 2 Türen eine Bedingung haben, heißen die Ordner noch lesbar):
   ls -d floorplan/*/ renders/*/
   md5sum floorplan/*reed_julian_zimmertuer_contact-{open,closed}*/base.png \
          renders/*reed_julian_zimmertuer_contact-{open,closed}*/base.png
   # b) allgemein: Prüfsumme des Basisbilds je Szenen-Ordner, doppelte Prüfsummen anzeigen
   for d in floorplan renders; do
     echo "== $d"
     for f in "$d"/*/; do printf '%s  %s\n' "$(md5sum < "$f/base.png" | cut -c1-32)" "$f"; done | sort
     echo "-- doppelte Prüfsummen in $d (soll leer sein):"
     for f in "$d"/*/; do md5sum < "$f/base.png"; done | sort | uniq -d
   done
   ```
   *Erwartung:* Die Ordner `…-open` und `…-closed` derselben Tür haben **verschiedene** Prüfsummen. Die
   Liste „doppelte Prüfsummen“ ist leer. Bis jetzt (Render vom 05.12.) waren `…reed_julian_zimmertuer_contact-open`
   und `-closed` gleich (beide `base.png` 1603040 Bytes). Ordner von früheren Renderläufen bleiben liegen:
   mit `ls -lt floorplan/` auf das Datum achten und nur die neuen vergleichen.
4. Sichtprüfung: je ein `base.png` aus `-open` und `-closed` öffnen. *Erwartung:* Die Tür ist einmal offen und einmal zu.

**Wenn etwas schiefgeht:** SH3D ohne Speichern schließen und die Sicherung aus Teil A zurückkopieren.
