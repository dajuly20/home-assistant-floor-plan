# Home Assistant Floor Plan Plugin for Sweet Home 3D

Turn your [Sweet Home 3D](https://www.sweethome3d.com/) interior design into a **live, interactive Home Assistant floor plan** — automatically rendered in 3D, with real-time state overlays for lights, sensors, binary sensors, covers, cameras, climate devices, and 20+ other entity types.

No manual image editing. No layout fiddling. Place your furniture, name it after your Home Assistant entities, click Start — and the plugin generates everything: photorealistic 3D renders, transparent overlays, and a ready-to-paste `picture-elements` YAML card.

<img src="doc/demo.gif" alt="Demo of the Home Assistant floor plan plugin" />

## Features

* **Photorealistic 3D Renders** — Uses Sweet Home 3D's rendering engines (YafaRay / SunFlow) to produce high-quality images of your actual floor plan, with accurate lighting and shadows
* **Live State Overlay** — Overlays interactive icons and labels directly on top of your floor plan for lights, sensors, binary sensors, covers, cameras, climate, and 20+ HA entity types
* **Automatic YAML Generation** — Produces a `picture-elements` card YAML that's ready to paste into Home Assistant — no manual positioning required
* **Three Rendering Modes** — CSS (recommended), Room Overlay, and Complete Renders — choose the trade-off between render count and image quality
* **Per-Entity Customization** — For every detected entity, configure display type (icon / label / badge), display conditions, tap/hold actions, icon overrides, position, opacity, scale, and background color
* **Smart Light Handling** — Groups lights by room, supports RGB/dimmable lights with live color and brightness, detects spot light groups, renders all light combinations
* **Door & Window States** — Renders doors and windows open or closed based on your Home Assistant `cover` or `binary_sensor` state
* **Binary Sensor Support** — Motion detectors, presence sensors, contact sensors and more appear as state icons that show/hide based on their on/off state
* **Person Entity Support** — `person.xxx` entities are displayed on the floor plan; initials are shown as a compact prefix instead of the full name
* **Night-Time Rendering** — Optionally generate a second render for night, automatically switching based on the HA `sun` integration
* **Image Caching** — Skips re-rendering unchanged images so iterating on your floor plan is fast
* **Live Render Preview** — A floating window shows the image being rendered in real time, with a progress counter and elapsed time
* **Camera Selection** — Pick any saved camera/viewpoint from your SH3D project as the render perspective; sync it instantly with the current 3D view using the **Sync** button
* **HA Entity Browser** — Fetch all entity IDs directly from HA to browse and verify names without leaving the plugin
* **Entity Matching** — The plugin highlights which SH3D furniture names match HA entity IDs (green) and which don't (orange), with fuzzy "Did you mean?" rename suggestions

## Rendering Modes

### CSS (Recommended)

A base image is rendered with all lights off. Then one image is rendered per light source with only that light on. The browser blends them in real time — no need to pre-render every possible combination.

Best choice for most setups: fewest renders, good quality, fast iteration.

### Room Overlay

One base image plus one transparent overlay per light. Lights in the same room are pre-rendered in all combinations for accurate light interaction. Fewer renders than Complete Renders, better accuracy than CSS for interacting lights.

### Complete Renders

Renders a separate image for every possible light combination across the entire floor. Maximum quality, maximum render time. Best for small homes or when light accuracy is critical.

## How To Use The Plugin

1. Download the latest plugin from the [releases](../../releases/latest) page and install it
2. Prepare your model following the [criteria](#preparation) below
3. Open your SH3D project
4. Start the plugin: **Tools → Home Assistant Floor Plan**
5. Connect to Home Assistant (see [HA Connection](#home-assistant-connection)) and click **Fetch entities** to verify entity names
6. Select the **camera** (perspective) to render from in the Camera dropdown
7. Adjust the [configuration options](#configuration-options)
8. Click **Start** — a live render preview window opens showing progress
9. After rendering, click **Yes** when prompted to open the output folder (opens two levels above the camera subfolder, so you land at the `floorplan/` root)
10. Copy the `floorplan/` folder and `floorplan.yaml` to your Home Assistant `/config/www/` path
11. In Home Assistant, create a `picture-elements` card and paste the contents of `floorplan.yaml`

## Configuration Options

<img src="doc/plugin-ui.png" alt="Plugin configuration window with Home Assistant integration" />

The configuration window shows two side-by-side trees:

* **Left — Detected SH3D entities**: all furniture pieces whose names match a known HA entity type, grouped by domain. Names are color-coded: **green** = matched in the fetched HA entity list, **orange** = not found.
* **Right — Available in Home Assistant**: all entity IDs fetched from your live HA instance, grouped by domain (populated after clicking **Fetch entities**).

Right-click any entity in the left tree to **Rename** it (opens the SH3D furniture properties dialog) or to see **"Did you mean?"** suggestions based on the closest HA entity IDs. Double-click to open the entity's option panel.

Each tree has a **Collapse All** button above it to quickly collapse all domain groups. Clicking a domain header toggles it open/closed (accordion mode).

| Option | Description |
| ------ | ----------- |
| Camera | Which saved viewpoint/camera to render from. Use the **Sync** button next to the dropdown to snap the plugin camera to the current SH3D 3D view position |
| Width / Height | Output resolution of the rendered images |
| Light mixing mode | [Rendering mode](#rendering-modes) to use |
| Render time | Date/time for the render — affects sun position, intensity and color |
| Night-time render | Second render for night mode, switches automatically via the [Sun](https://www.home-assistant.io/integrations/sun/) integration |
| Renderer | YafaRay or SunFlow rendering engine |
| Image format | PNG or JPEG output |
| Quality | Low or high render quality |
| Sensitivity | \[1–100\] Pixel difference threshold for room overlay transparent backgrounds |
| Output directory | Local path on your PC where images and YAML are saved |
| HA base path | HA path where floor plan images are served (default: `/local/floorplan`) |

When rendering starts, a **live preview window** opens showing the current image being rendered, a `done / total` progress counter, and a running **elapsed time** timer. Click **Stop** in that window to cancel at any time. When finished, the plugin shows the total render duration and asks whether to open the output folder directly.

### Entity Options

| <img src="doc/entityOptionsLights.png" alt="Light entity options" /><br>**Light options** | <img src="doc/entityOptionsFurniture.png" alt="Binary sensor and furniture entity options" /><br>**Binary sensor & furniture options** | <img src="doc/entityOptionsDoorOrWindow.png" alt="Door and window entity options" /><br>**Door & window options** |
| --- | --- | --- |

> [!NOTE]
> Settings that were modified from their default values are displayed in red

| Option | Applies to | Description |
| ------ | ---------- | ----------- |
| Display type | All | How the entity appears: `state-icon`, `state-label`, or `state-badge`. See [Elements](https://www.home-assistant.io/dashboards/picture-elements/#elements) |
| Icon override | All (icon mode) | Override the default entity icon, e.g. `mdi:motion-sensor` |
| Attribute | Sensors (label mode) | Show a specific entity attribute instead of the state value, e.g. `battery_level`, `unit_of_measurement` |
| Additional entities | Label mode | Comma-separated extra entity IDs rendered as labels stacked below this one, e.g. `sensor.room_humidity`. Append `\|attribute` to show an attribute |
| Entities | `device.*` markers | Comma-separated entity IDs of the device to show in one oval (first = top line). **Load from HA** fetches the device's entities via `/api/template`; delete the ones you don't want |
| Display condition | All | When to show the entity: Always, Never, Available, When On, When Off |
| Tap action | All | What happens on click. See [Tap action](https://www.home-assistant.io/dashboards/actions/#tap-action) |
| Double tap action | All | See [Double tap action](https://www.home-assistant.io/dashboards/actions/#double-tap-action) |
| Hold action | All | See [Hold action](https://www.home-assistant.io/dashboards/actions/#hold-action) |
| Position | All | Override the auto-calculated icon/label position (top/left %) |
| Opacity | All | Icon/label opacity (0–100%) |
| Scale | All | Icon/label size scale (0–100%) |
| Background color | All | CSS color string for the icon background |
| Display furniture condition | Non-light, non-door entities | Show/hide the 3D furniture object based on entity state (`always`, `state equals`, `state not equals`) |
| Open door/window condition | Doors & windows | Render door/window open or closed based on entity state |
| Always on | Lights only | Remove the light's icon and keep it always rendered as on |
| Is RGB(W)/dimmable | Lights only | Sync light color and brightness from HA (requires [config-template-card](https://github.com/iantrich/config-template-card), CSS mode only) |

  :clipboard: **Note for doors/windows:** Whatever you set up in SH3D is rendered as the **open** state. The plugin renders the **closed** state on its own by removing the opening.
  1. Pick a model from the *Doors and windows* catalog category that comes **closed** and has a movable leaf, e.g. *Door*, *Front door*, *Rounded door*, *Window*, *Double window*, *French window* or *Slider window* (German catalog: *Tür*, *Vordertür*, *Abgerundete Tür*, *Fenster*, *Doppelfenster*, *Französisches Fenster*, *Schiebefenster*). Don't use *Open door* (*Geöffnete Tür*): it is modelled open, so its "closed" image looks open too. Models without movable parts (*Door frame*, *Garage door*, *Fixed window*, …) can't be opened at all. *Sliding doors* (*Schiebetür*, category *Bedroom*) is a wardrobe door, not a door/window, and doesn't work either.
  2. Name it after the HA entity and open the leaf: **Modify furniture → Modify openings…**, drag the leaf open (about 70–90° reads well from above), then save.
  3. In the entity options set **Open door/window** to `State is...` with the **raw HA state**, not the translated label.

  Example: a reed contact `binary_sensor.reed_bedroom_door_contact` reports `on` while the door is open, so use `State is...` → `on`. For a `cover` use `open`.

  The options dialog and the entity tree show a :warning: warning when the model can't be closed (no movable parts, leaf never opened, or an *Open door* model). Otherwise both images come out identical. Every door/window with an open condition doubles the number of renders.

  :warning: **Note for RGB/dimmable lights:** Only supported in CSS rendering mode.

## Preparation

* Name each light source in SH3D with its Home Assistant entity ID, e.g. `light.kitchen_ceiling`
* Only light sources that are **visible** and have **power > 0%** are rendered
* Multiple light sources controlled by the same switch (e.g. spotlights) should share the same name
* Enter a **description** on the SH3D furniture piece to use it as a tooltip in Home Assistant
* Rooms that share lighting (e.g. separated by a glass door) can be given the same room name to treat them as one
* To include state icons for sensors and other entities, set the furniture name to the Home Assistant entity ID. Supported entity types:
  * `air_quality.xxx`
  * `alarm_control_panel.xxx`
  * `assist_satellite.xxx`
  * `binary_sensor.xxx`
  * `button.xxx`
  * `camera.xxx`
  * `climate.xxx`
  * `cover.xxx`
  * `device_tracker.xxx`
  * `fan.xxx`
  * `humidifier.xxx`
  * `input_boolean.xxx`
  * `input_button.xxx`
  * `lawn_mower.xxx`
  * `light.xxx`
  * `lock.xxx`
  * `media_player.xxx`
  * `person.xxx`
  * `remote.xxx`
  * `sensor.xxx`
  * `siren.xxx`
  * `switch.xxx`
  * `sun.xxx`
  * `todo.xxx`
  * `update.xxx`
  * `vacuum.xxx`
  * `valve.xxx`
  * `water_header.xxx`
  * `weather.xxx`

## Binary Sensors

Binary sensors (motion detectors, door contacts, presence sensors, etc.) are fully supported. Place any 3D object in SH3D and name it `binary_sensor.your_entity_id` to include it as a state icon on your floor plan.

### Setup

1. In Sweet Home 3D, select any furniture piece and set its **name** to the HA entity ID, e.g. `binary_sensor.motion_hallway`
2. Optionally set the **description** to display as a tooltip in Home Assistant
3. The plugin auto-detects it and adds a `state-icon` element to the YAML

### Default Behavior

| Property | Binary Sensor default |
| -------- | -------------------- |
| Display type | Icon (`state-icon`) |
| Tap action | More Info (opens HA entity details popup) |
| Double tap action | None |
| Hold action | More Info |
| Position | Auto-calculated from 3D position |

> Binary sensors are pure UI overlays — they do not affect the 3D renders themselves.

### Key Options

**Display Condition** — Control when the icon appears:

* `When On`: Show icon only when sensor is triggered (ideal for motion/presence)
* `When Off`: Show icon when sensor is in normal/off state
* `Available`: Hide when entity is unavailable
* `Always`: Always visible

**Display Furniture Condition** — Show or hide the 3D furniture object itself based on sensor state. Useful for representing occupied chairs, open doors, or active equipment visually in the floor plan:

* `Always`: Furniture always visible
* `State equals [value]`: Show only when state matches
* `State not equals [value]`: Show only when state doesn't match

**Icon Override** — Use a specific MDI icon, e.g. `mdi:motion-sensor`, `mdi:door-open`, `mdi:smoke-detector`

**Active Color** (Icon display type only) — Override the icon's color when the entity is active/on, e.g. `#1e88e5`. HA computes a `state-icon`'s color from CSS custom properties; this field emits them in the element's `style:` block:

```yaml
--state-<domain>-active-color: "<color>"
```

If **Active color device class** is also set (e.g. `door`), a more specific variable is emitted in addition:

```yaml
--state-<domain>-<device_class>-on-color: "<color>"
```

Example: a door contact sensor with Icon Override `mdi:snowflake-alert`, Active Color `#1e88e5`, Display Condition `When On`, and Active color device class `door` shows a blue snowflake icon only while the door is open.

> Never set Active Color on a light — it would override the light's real RGB color.

### Entity Options Screenshot

<img src="doc/entityOptionsFurniture.png" alt="Binary sensor and furniture entity options panel" />

### YAML Example

Motion sensor that only appears when triggered, with a custom icon and red background:

```yaml
- type: conditional
  conditions:
    - condition: state
      entity: binary_sensor.motion_hallway
      state: on
  elements:
    - type: state-icon
      entity: binary_sensor.motion_hallway
      title: Hallway Motion
      icon: mdi:motion-sensor
      style:
        top: 45.23%
        left: 32.67%
        border-radius: 50%
        text-align: center
        background-color: rgba(255, 0, 0, 0.5)
        opacity: 80%
        transform: translate(-50%, -50%) scale(100%)
      tap_action:
        action: more-info
      double_tap_action:
        action: none
      hold_action:
        action: more-info
```

### Comparison: Binary Sensor vs Light vs Door/Window

| Feature | Light | Door/Window | Binary Sensor |
| ------- | ----- | ----------- | ------------- |
| 3D rendering effect | ✅ Light glow | ✅ Open/closed geometry | ❌ Overlay only |
| Default display type | Icon | Icon | Icon |
| Default tap action | Toggle | Toggle | More Info |
| Always On option | ✅ | ❌ | ❌ |
| RGB/dimmable option | ✅ | ❌ | ❌ |
| Open condition | ❌ | ✅ | ❌ |
| Display Furniture Condition | ❌ | ❌ | ✅ |
| Icon Override | ✅ | ✅ | ✅ |
| Display Condition | ✅ | ✅ | ✅ |
| Position / Opacity / Scale | ✅ | ✅ | ✅ |

### Workaround: State-Dependent Icons

The plugin generates one icon per entity (no automatic on/off icon switching). To show different icons for different states, add the same entity twice with different icon overrides and display conditions:

* One furniture piece named `binary_sensor.motion_hallway` with `icon: mdi:motion-sensor` and Display Condition: `When On`
* A second furniture piece at the same position with `icon: mdi:motion-sensor-off` and Display Condition: `When Off`

## Sensors & Temperature Display

Sensors (`sensor.xxx`) are the most common way to display numerical values like temperature, humidity, CO₂, or battery levels on your floor plan.

### How Sensor Display Works

When you name a furniture piece `sensor.temperature_living_room`, the plugin automatically sets the display type to **Label** (`state-label`) — meaning the current state value is shown as text directly on the floor plan, e.g. **"21.5 °C"**.

> Sensors and [climate entities](#climate-entities) are the only entity types where the default is Label instead of Icon. Every other entity type defaults to Icon.

### Sensor Setup

1. In Sweet Home 3D, place any small furniture object (e.g. a simple box) at the sensor location
2. Set its **name** to the HA entity ID, e.g. `sensor.temperature_living_room`
3. Set its **description** to use as a tooltip in Home Assistant (e.g. "Living Room Temperature")
4. The plugin auto-detects it and generates a `state-label` element — no configuration needed

### The Attribute Field

By default, the label shows the entity's **state** value. Use the **Attribute** field to show a specific attribute instead:

| Example | What it shows |
| ------- | ------------- |
| *(empty)* | Entity state — e.g. `21.5` (the number, unit comes from HA) |
| `unit_of_measurement` | Just the unit — e.g. `°C` |
| `battery_level` | Battery percentage of the sensor |
| `last_changed` | Last time the value changed |

The Attribute field is only visible in the entity options panel when Display Type is set to **Label**.

### The Additional Entities Field

To show more than one value at the same spot — e.g. temperature **and** humidity — use the **Additional entities** field (only visible when Display Type is **Label**). Enter a comma-separated list of entity IDs. All values are rendered into **one oval**, one value per line: the primary `state-label` carries the background pill (with extra bottom padding), the extra `state-label`s sit transparently below it (3% offset per line). They inherit the primary marker's position, style, actions and display condition.

> HA's `picture-elements` `state-label` can only show a single entity's state and has no template support, so a real one-line "23.3 / 57" needs a combined [template sensor / helper](#sensors--temperature-display) in Home Assistant. The Additional entities field is the closest pure-plugin approximation (stacked lines inside one pill).

| Example | Result |
| ------- | ------ |
| `sensor.humidity_living_room` | Temperature on the first line, humidity on the second, one pill |
| `sensor.humidity_living_room, sensor.co2_living_room` | Three lines in one pill |
| `climate.living_room\|current_temperature` | Append `\|attribute` to show an attribute of the extra entity instead of its state |

Because line spacing is a fixed percentage and the pill height is estimated from the line count, you may need to fine-tune `scale` / `position` after generating.

### Device markers (`device.*`)

Instead of naming a furniture piece after a single entity, you can name it after a **Home Assistant device** and pick its entities in the plugin — no entity IDs to type.

1. Name the furniture piece `device.<device name>` (the name shown on the device page in HA, e.g. `device.GrossesBad_TempHumid`) or `device.<device id>` (the hex id from the device page URL).
2. Open the entity options, keep Display Type = **Label**, and click **Load from HA** next to the **Entities** field. The plugin resolves the device via `/api/template` (`device_id()` accepts the name or id) and fills in all of the device's entity IDs.
3. Delete the ones you don't want and reorder the rest (first = top line).
4. Generate — the selected entities are rendered as one oval, same as the Additional entities field.

Requires a working [Home Assistant connection](#home-assistant-connection) (URL + token). If `/api/template` is unavailable you can still type the entity IDs into the field manually.

After **Fetch entities**, HA devices are pulled too (via `/api/template`) and listed as `device.<name>` in the **Select entities** dialog under the `device` group, and offered as **Did you mean?** rename suggestions for furniture — same as normal entities. You still create and name the furniture piece yourself in Sweet Home 3D.

### YAML Example

A temperature sensor with default settings generates:

```yaml
- type: state-label
  entity: sensor.temperature_living_room
  title: Living Room Temperature
  style:
    top: 38.10%
    left: 55.20%
    border-radius: 50%
    text-align: center
    background-color: rgba(255, 255, 255, 0.3)
    opacity: 100%
    transform: translate(-50%, -50%) scale(100%)
  tap_action:
    action: more-info
  double_tap_action:
    action: none
  hold_action:
    action: more-info
```

With a specific attribute (e.g. `battery_level`):

```yaml
- type: state-label
  entity: sensor.temperature_living_room
  title: Living Room Temperature
  attribute: battery_level
  style:
    # ... same as above
```

### Sensor Display Tips

* Make the background transparent (`rgba(0,0,0,0)`) for a clean look without a white circle
* Reduce scale (e.g. 70%) to make the text smaller and less intrusive
* Use Display Condition **Available** to hide the label when the sensor is offline

## Climate Entities

`climate.xxx` entities (thermostats, AC units, radiator valves, etc.) default to the same combined-oval label used for [multiple sensor values](#the-additional-entities-field), showing the HVAC mode plus both temperature readings in one pill — e.g. **"Idle · 29.4 °C · 7.0 °C"**.

### Default Behavior

| Property | Climate default |
| -------- | ---------------- |
| Display type | Label (`state-label`, combined oval) |
| Primary line | HVAC mode / state (e.g. "Idle", "Heating") |
| Additional entities | `<entity>\|current_temperature`, `<entity>\|temperature` |
| Tap action | More Info — opens HA's native climate dialog (mode dial, +/- buttons, etc.) |

### YAML Example

A climate entity with default settings generates one pill out of three stacked `state-label` elements — the mode, the current temperature, and the target temperature:

```yaml
- type: state-label
  entity: climate.living_room
  title: Living Room Thermostat
  style:
    border-radius: 16px
    padding: 3px 10px 1.65em
    background-color: rgba(255, 255, 255, 0.3)
    # ...
  tap_action:
    action: more-info
- type: state-label
  entity: climate.living_room
  title: climate.living_room
  attribute: current_temperature
  style:
    background-color: transparent
    # ...
  tap_action:
    action: more-info
- type: state-label
  entity: climate.living_room
  title: climate.living_room
  attribute: temperature
  style:
    background-color: transparent
    # ...
  tap_action:
    action: more-info
```

### Customizing

Use the **Attribute** / **Additional entities** fields in the entity options panel to show fewer or different values (e.g. drop the target temperature and keep only mode + current temperature), or switch Display Type back to **Icon**.

> Climate markers placed before this default existed keep their previously saved settings (Icon + Toggle). Click **Reset to defaults** in the entity options panel to pick up the new combined-oval + More Info behavior.

## Calendar Entities

`calendar.xxx` entities default to a Label showing the **message** attribute (the current or
next event's title) — a calendar entity's raw state is just `on`/`off` (whether an event is
happening right now), which isn't useful on its own.

Tap action defaults to **More Info**, which opens Home Assistant's native calendar dialog — a
full month view with all events. That's the only place a real calendar can be shown; a
`picture-elements` overlay can only ever display one short text value, never an actual
calendar grid.

## To-do List Entities

`todo.xxx` entities default to a Label too — unlike calendars, a to-do list's raw **state**
is already the useful value (the number of open items), so no attribute override is needed.

Tap action defaults to **More Info**, which opens the full list in Home Assistant.

## Person Entities

`person.xxx` entities are supported as floor plan overlays — useful for showing who is home and roughly where they are.

### Setup

1. Place any furniture piece in SH3D and set its **name** to the HA entity ID, e.g. `person.julian`
2. Optionally set the **description** as a tooltip
3. The plugin auto-detects it and generates a `state-icon` element

### Display

The entity prefix shown in the plugin UI uses **initials** instead of the full name (e.g. `JW` for `person.julian_wiche`) to keep the tree compact when you have multiple people.

### Default Behavior

| Property | Person default |
| -------- | -------------- |
| Display type | Icon (`state-icon`) |
| Tap action | More Info |
| Position | Auto-calculated from 3D position |

> Person entities are pure UI overlays and do not affect the 3D renders themselves.

## Suggestions

For best results:

* Set the SH3D 3D view time to **8:00 AM** and disable ceiling lights for a clean daytime render
* Use the **description field** of SH3D furniture as tooltips — they appear on hover in Home Assistant
* For **binary sensors** like motion detectors, set Display Condition to **When On** so the icon only appears when triggered
* Use **icon overrides** (`mdi:motion-sensor`, `mdi:smoke-detector`, `mdi:door-open`, etc.) for clearer, context-specific icons
* Use **Display Furniture Condition** on a seat or presence indicator to visually reflect occupancy in the 3D floor plan

When using **Room Overlay** light mixing mode:

* Use a dark background for the 3D view (can be made transparent later in an image editor)
* Close all doors between individually lit rooms

## Home Assistant Connection

The plugin connects to your Home Assistant instance to fetch all available entity IDs. This lets you browse and verify entity names without leaving the plugin, and enables the green/orange match highlighting in the entity tree.

### Step 1 — Enter your HA URL

In the plugin window, enter your HA address in the **HA URL** field, e.g. `http://homeassistant.local:8123` or `https://my-ha.duckdns.org`.

### Step 2 — Authenticate

#### Option A: Login with one click (recommended)

1. Click **"Login to HA"** next to the URL field
2. Your browser opens the Home Assistant login page
3. Log in as usual — the plugin receives the token automatically in the background

#### Option B: Long-Lived Access Token

Use this if your HA instance is on HTTPS (OAuth's localhost redirect doesn't work there) or you simply prefer not to use the browser login flow.

1. In Home Assistant, go to your **Profile → Long-lived access tokens**
2. Click **"Create token"**, give it a name (e.g. `SweetHome3D`), confirm and copy it immediately
3. Paste it into the **HA API Token** field in the plugin window (next to the URL/login row) — it's saved as you type, no separate save step needed

### Step 3 — Fetch entities

Click **"Fetch entities"** to load all entity IDs from HA. The count appears next to the button (e.g. `2830 entities`). The right tree in the main window updates to show all HA entities grouped by domain.

Click **"Select entities"** to browse the full list in a searchable dialog with a domain filter dropdown.

Click **"Check entities"** to re-run the green/orange matching against the current HA cache at any time.

Right-click an entity in the right tree for **Rename...** (if it's already backed by SH3D furniture), **Open in Home Assistant** (opens its history page in your browser), and **Copy to clipboard**.

### Connection status

The status dot below the URL/token row reflects the *real* state, not just "a token is stored":

| Status | Meaning |
| ------ | ------- |
| ⚪ Not logged in | No token saved yet |
| ⚪ Checking... | Verifying the saved token against HA (runs automatically whenever you open the plugin window) |
| 🟢 Connected | Token verified against `GET /api/` |
| 🔴 Login expired - please log in again | A token is saved but HA rejected it (revoked, expired, or HA was reinstalled) — log in again or paste a fresh Long-Lived Access Token |

> [!NOTE]
> The access token is saved inside your SweetHome3D project file (`.sh3d`). Do not share that file publicly.

## Frequently Asked Questions

* **Where should I copy the generated files?**
  Copy the `floorplan/` folder and `floorplan.yaml` to your HA path, e.g. `/config/www`. Then reference them as `/local/floorplan/...` in the card.

* **How do I set the rendering perspective?**
  Use the **Camera** dropdown in the plugin window to select any stored viewpoint from your SH3D project. Save a viewpoint in SH3D via *3D View → Store point of view* before opening the plugin.

* **Some of my furniture names are shown in orange — what does that mean?**
  Orange means the furniture name was not found in the entity list fetched from HA. Click **"Check entities"** after fetching to refresh the colors. Right-click the entity for rename suggestions.

* **How do I change rendering settings (antialiasing, etc.)?**
  Before starting the plugin, go to **Create photo...** in SH3D and adjust settings. You don't need to render anything — just change the settings and close.

* **Can I work on the SH3D project while rendering?**
  No. The plugin renders images one by one. Don't touch the 3D view during rendering. Use the **Stop** button in the render preview window to cancel.

* **What's the difference between `renders/` and `floorplan/`?**
  `renders/` contains raw SH3D output. `floorplan/` contains processed images ready for HA. In CSS mode they're nearly identical. In Room Overlay mode, `floorplan/` has transparent backgrounds applied.

* **What does "Use existing renders" do?**
  Skips re-rendering images that already exist in `renders/`. Useful when you've already rendered with one mode and want to switch to another without re-rendering everything.

  The plugin also **automatically detects** whether a re-render is actually needed: it fingerprints everything that affects the rendered images themselves — camera, resolution/format, rendering times, light mixing mode, which lights exist and how they're configured, and any furniture visibility/open conditions (doors, windows, presence-based furniture). Changes to anything else (icons, labels, tap actions, marker position/color, sensors, switches, climate entities, etc.) only affect `floorplan.yaml`, not the images, so they never trigger a re-render. If nothing render-affecting changed since the last successful run, the checkbox above is honored as normal (fast reuse); if something did change, a full re-render is forced for that run regardless of the checkbox, so stale images are never silently reused.

* **My binary sensor icon position is off — what do I do?**
  Auto-position is calculated from the 3D model position. If it's off (especially at non-standard resolutions), manually override the position in the entity options panel.

## Possible Future Enhancements

* [x] Allow selecting renderer (SunFlow/Yafaray)
* [x] Allow selecting quality (high/low)
* [x] Allow selecting date/time of render
* [x] Create multiple renders for multiple hours of the day and display in Home Assistant according to local time
* [x] Allow stopping rendering thread (single click)
* [x] Allow enabling/disabling/configuring state-icon
* [x] Support including sensors state-icons/labels for other items
* [x] Make sure state-icons/labels do not overlap
* [x] Allow using existing rendered images and just re-create overlays and YAML
* [x] Show live render preview during rendering
* [x] Allow overriding state-icons/labels positions, and save persistently
* [x] Allow defining, per entity, if it should be an icon or label, and save persistently
* [x] Fetch HA entity list directly from the plugin (HA API integration)
* [x] Camera/perspective selector — pick any saved viewpoint, sync with current 3D view via Sync button
* [x] Entity name matching with green/orange highlighting and rename suggestions
* [x] Person entity support with initials display
* [x] Render duration timer in progress window and finish dialog
* [x] Collapse All button and accordion mode for entity trees
* [ ] Support fans with animated gif/png with css3 image rotation
* [ ] Auto-upload generated files to Home Assistant after rendering
* [ ] CLI / headless rendering mode for server-side use
