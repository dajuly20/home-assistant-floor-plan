# CLAUDE.md — Home Assistant Floor Plan Plugin for Sweet Home 3D

## Project Overview

Java 8 plugin for Sweet Home 3D (SH3D) that renders a home as floor-plan images and writes a
Home Assistant Lovelace `picture-elements` card (`floorplan.yaml`) with entity overlays
(lights, sensors, doors/windows, climate, person, calendar, todo, devices, …).
Fork of shmuelzon/home-assistant-floor-plan with extra HA-API integration features.

## Build System

```bash
make              # Build → HomeAssistantFloorPlanPlugin-<git describe>.sh3p
make V=1          # Verbose (show the real javac/jar commands)
make install      # Copy .sh3p to ~/.eteks/sweethome3d/plugins/ (removes older versions first)
make test         # install + launch SH3D 7.5 with a Java <= 21 (it crashes on Java 27; override TEST_JAVA=…)
make clean        # Remove build/ and *.sh3p
make distclean    # clean + remove dl/
```

- Each `.java` is compiled separately (`javac -source/-target 1.8`, classpath `dl/*:src`) into `build/`, then jarred.
- If not inside a container and `docker` is available, `javac`/`jar` run in `eclipse-temurin:8-noble`
  (falls back to the `default` Docker context if the current one is broken). Otherwise local Java is used.
- `dl/` deps (SweetHome3D-7.5.jar, j3dcore.jar, vecmath.jar) are downloaded with `wget` on first build.
- `ApplicationPlugin.properties` is passed through `envsubst` to fill `${VERSION}` / `${BUILD_TIME}`;
  that rule is forced every run so the shown version/build time never goes stale.
- The plugin file name comes from `git describe --always --tags`, e.g.
  `HomeAssistantFloorPlanPlugin-before-device-groups-10-gc2af9fa.sh3p`. Built `.sh3p` files are gitignored.

## Source Layout

Everything is in `src/com/shmuelzon/HomeAssistantFloorPlan/` (~5.8k lines, no external libraries):

| File | Role |
|------|------|
| `Plugin.java` | SH3D entry point; one `PluginAction` (Tools menu) that creates `Controller` + `Panel` |
| `Controller.java` | Core: entity discovery, light grouping, scene building, rendering, image compositing, YAML output, HA REST/template API, login flow, entity cache, render fingerprint |
| `Entity.java` | One HA entity = one or more furniture pieces with the same name. Per-entity options, defaults per domain, YAML generation (`buildYaml`, `buildOvalYaml`), light power and door/window open/close during rendering |
| `Panel.java` | Main Swing dialog: settings, SH3D entity tree, HA entity browser (search, domain filter), login/fetch buttons, start/stop with progress |
| `EntityOptionsPanel.java` | Per-entity options dialog (display type, actions, position, colors, conditions, device entities) |
| `Scene.java` / `Scenes.java` | Scenes = every render time × every show/hide combination × every open/close combination; each scene gets HA `conditions` |
| `Settings.java` | Key/value store in the `.sh3d` file (`home.setProperty`, prefix `com.shmuelzon.HomeAssistantFloorPlan.`); strips XML-illegal control chars |
| `Utils.java` | `bytesToHex` only (used for MD5 hashes) |
| `SimpleDocumentListener.java` | Swing `DocumentListener` helper |
| `ApplicationPlugin.properties` | Plugin metadata **and all UI strings** (loaded via `ResourceBundle`) |

## How It Works

- **Entity discovery** (`Controller.createHomeAssistantEntities`): visible furniture (groups searched too) whose
  **name is an HA entity id** with a known domain prefix (`isHomeAssistantEntity` list: `light.`, `sensor.`,
  `binary_sensor.`, `climate.`, `person.`, `todo.`, …, plus the plugin's own `device.` prefix). Pieces with the same
  name become one `Entity`. Lights with power 0 are skipped. With "all levels visible" off, only the selected level counts.
- **Adding a new HA domain**: add the prefix to `isHomeAssistantEntity` and, if needed, defaults in
  `Entity.defaultDisplayType()` / `defaultAttribute()` / `defaultAdditionalEntities()` / `defaultAction()`.
- **Light mixing modes** (`LightMixingMode`): `CSS` (one group per light, browser blends), `OVERLAY` (groups per room,
  every combination rendered), `FULL` (one "Home" group, every combination). Render count grows as 2^n per group.
- **Rendering**: SunFlow or YafaRay through SH3D's photo renderer. Output goes to `<outputDir>/renders/` and
  `<outputDir>/floorplan/`, YAML to `<outputDir>/floorplan.yaml`; image URLs in YAML use the HA base folder
  (e.g. `/local/floorplan`) plus `?version=<hash>` for cache busting.
- **Re-render detection**: `computeRenderFingerprint()` (camera, resolution, mode, times, lights, furniture conditions)
  is stored after each successful run; when it changes, "use existing renders" is ignored for that run.
- **Device groups**: an entity named `device.<name or id>` shows several entities of one HA device in one oval.
  `resolveDeviceEntityIds` / `fetchDeviceNamesFromHomeAssistant` use HA's `/api/template` endpoint.
- **HA connection**: URL + long-lived token stored in the project. "Login to HA" runs the HA auth-code flow with a
  local `127.0.0.1` callback for `http://` URLs; for `https://` it opens `/profile/security` so the user can create
  a token (`HTTPS_TOKEN_REQUIRED`). Entity ids are fetched from `/api/states` and cached in settings.

## Conventions / Gotchas

- **Settings keys are part of the saved file format.** Entity settings are stored as `<entityName>.<setting>`.
  Don't rename existing keys, even misspelled ones (`renderHeigh`, `CONTROLLER_SENSITIVTY`), or old projects lose their settings.
- Each option has a `getX` / `setX` / `isXModified`; "modified" means a key exists in settings, and
  `resetToDefaults()` deletes them. Defaults come from `loadDefaultAttributes()`.
- New UI text goes into `ApplicationPlugin.properties` as `HomeAssistantFloorPlan.Panel.<component>.text`.
- Stay Java 8 compatible (no `var`, no newer APIs). Swing work belongs on the EDT; HA calls use `SwingWorker` or threads.
- Doors/windows are opened/closed by changing model transformations; catalog models that are open by design
  (`eTeks#openDoor`) cannot be closed (`Entity.canBeClosed()`), and the UI warns about this.

## Arbeitsweise: Koordinator + Team

- **Product Owner:** Julian. Entscheidet Umfang und Reihenfolge.
- **Koordinator:** die Hauptsitzung. Plant in `BACKLOG.md`, verteilt Aufgaben an die Subagents, prüft die Ergebnisse,
  macht Live-Schritte (`make install`/`make test`, Sweet Home 3D, Home Assistant) mit Julian und committet.
- **Team** (`.claude/agents/`): `plugin-entwickler`, `gui-entwickler`, `qa-tester`, `code-reviewer`, `ha-experte`, `doku-ux`.
  Unabhängige Aufgaben parallel vergeben. Jeder Auftrag nennt Ziel, Dateien, Grenzen und was „fertig“ heißt.
- `.claude/` steht in `.gitignore`, die Agenten-Definitionen sind also nur lokal.

**Definition of Done (je Aufgabe)**
1. `make` grün; sobald vorhanden auch `make check`. Neue Logik ist vom Smoke-Test abgedeckt, wo das ohne GUI geht.
2. `code-reviewer` hat den Diff geprüft, blockierende Befunde sind behoben.
3. Geändertes YAML hat der `ha-experte` geprüft; geänderte Oberfläche hat eine Klick-Anleitung für den Live-Test.
4. Der Koordinator hat das Ergebnis selbst angesehen, dann Commit und Eintrag in `BACKLOG.md`.

**Harte Regeln (für alle, auch Subagents)**
- Echte `.sh3d`-Dateien (z. B. `../SweetWrongVersionWG/wg_floorplan*.sh3d`) nie überschreiben. Nur mit Kopien arbeiten.
- Home Assistant nur lesend; Tokens nie ausgeben.
- Subagents committen nicht und starten weder Sweet Home 3D noch `make install`.

## Testing

No automated tests. Test with `make test` → open a `.sh3d` project → Tools → Home Assistant Floor Plan, render, and check
the generated `floorplan.yaml` / images (ideally in a real HA dashboard).

## Repo Notes

- Remotes: `origin` = dajuly20 fork (main development), `upstream` = shmuelzon original, `nstod` = fork with base-folder feature.
- `master` is the working branch; feature branches exist on `origin` (`feature/ha-integration-improvements`,
  `feature/ha-api-entity-loader`, `feature/auto-upload`, `refactor/encapsulate-fork-features`).
- Root `*.md` files besides README/CONTRIBUTING are German design notes and user guides (combined oval,
  binary sensors, temperature + humidity plan), not build input.
- CI (`.github/workflows/main.yml`): Temurin 8, `make`, uploads the `.sh3p` as a build artifact; on a created
  release it also attaches it to the GitHub release.
