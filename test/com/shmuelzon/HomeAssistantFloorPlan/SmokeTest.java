package com.shmuelzon.HomeAssistantFloorPlan;

import java.io.File;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.eteks.sweethome3d.io.HomeFileRecorder;
import com.eteks.sweethome3d.model.CatalogLight;
import com.eteks.sweethome3d.model.CatalogPieceOfFurniture;
import com.eteks.sweethome3d.model.Home;
import com.eteks.sweethome3d.model.HomeLight;
import com.eteks.sweethome3d.model.HomePieceOfFurniture;
import com.eteks.sweethome3d.model.LightSource;

/**
 * Headless smoke test (make check).
 *
 * Usage: java -Djava.awt.headless=true ... SmokeTest [path/to/COPY.sh3d]
 *
 * Without an argument a small Home is built in memory (no private data).
 * With an argument, the given .sh3d is read. ALWAYS pass a copy: the Controller
 * writes plugin settings into the in-memory Home. This test never saves anything.
 *
 * Any exception (or an empty result for the built-in fixture) gives exit code != 0.
 */
public class SmokeTest {

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        try {
            run(args);
            System.out.println("SMOKE TEST: OK");
            System.exit(0);
        } catch (Throwable t) {
            System.out.flush();
            System.err.println("SMOKE TEST: FAILED");
            t.printStackTrace();
            System.exit(1);
        }
    }

    private static void run(String[] args) throws Exception {
        Home home;
        boolean builtIn = args.length == 0 || args[0].isEmpty();
        if (builtIn) {
            System.out.println("== Input: built-in in-memory fixture");
            home = buildFixtureHome();
        } else {
            File file = new File(args[0]);
            System.out.println("== Input: " + file.getAbsolutePath() + " (" + file.length() + " bytes)");
            if (!file.isFile())
                throw new IllegalArgumentException("File not found: " + file);
            long t0 = System.currentTimeMillis();
            home = new HomeFileRecorder().readHome(file.getAbsolutePath());
            System.out.println("Loaded in " + (System.currentTimeMillis() - t0) + " ms, version "
                + home.getVersion() + ", furniture (top level): " + home.getFurniture().size()
                + ", levels: " + home.getLevels().size()
                + ", rooms: " + home.getRooms().size());
            int pluginProps = 0;
            for (String name : home.getPropertyNames())
                if (name.startsWith("com.shmuelzon.HomeAssistantFloorPlan."))
                    pluginProps++;
            System.out.println("Plugin settings stored in file: " + pluginProps);
        }

        long t0 = System.currentTimeMillis();
        Controller controller = new Controller(home);
        System.out.println("Controller created in " + (System.currentTimeMillis() - t0) + " ms");

        List<Entity> lights = controller.getLightEntities();
        List<Entity> others = controller.getOtherEntities();
        System.out.println();
        System.out.println("== Light entities: " + lights.size());
        for (Entity e : lights)
            printEntity(e);
        System.out.println();
        System.out.println("== Other entities: " + others.size());
        for (Entity e : others)
            printEntity(e);

        System.out.println();
        Map<String, List<Entity>> groups = controller.getLightsGroups();
        System.out.println("== Light groups: " + groups.size());
        for (Map.Entry<String, List<Entity>> g : groups.entrySet())
            System.out.println("  " + g.getKey() + ": " + g.getValue().size() + " light(s)");
        System.out.println("Number of renders: " + controller.getNumberOfTotalRenders());

        // Same code path as Controller.render() uses for the entity overlay, without rendering.
        Method m = Controller.class.getDeclaredMethod("generateEntitiesYaml");
        m.setAccessible(true);
        String yaml = (String) m.invoke(controller);
        System.out.println();
        System.out.println("== Entities YAML (" + yaml.length() + " chars)");
        System.out.println(yaml);

        for (Entity e : others)
            if (e.isDeviceGroupWithoutEntities())
                System.out.println("WARNING: " + e.getName() + " has no entities selected (not shown in YAML)");

        if (builtIn) {
            check(lights.size() == 1, "expected 1 light entity, got " + lights.size());
            check(others.size() == 3, "expected 3 other entities, got " + others.size());
            for (String id : new String[] {"light.test", "sensor.temp", "binary_sensor.door"})
                check(yaml.contains(id), "YAML does not mention " + id);
            checkDeviceGroup(home, controller, m, yaml);
            checkLeadingPipeAttribute(controller, m);
        }
        checkRenderReuse();
    }

    /* R-2: Attribute "|attr" (= own entity) together with Additional entities used to throw
     * IndexOutOfBoundsException in Entity.buildYaml, aborting the render without floorplan.yaml. */
    private static void checkLeadingPipeAttribute(Controller controller, Method generateYaml) throws Exception {
        Entity sensor = findEntity(controller, "sensor.temp");
        sensor.setDisplayType(Entity.DisplayType.LABEL);
        sensor.setAttribute("|current_temperature");
        sensor.setAdditionalEntities("sensor.temp_outdoor");
        String yaml = (String) generateYaml.invoke(controller);
        System.out.println();
        System.out.println("== Entities YAML with sensor.temp attribute \"|current_temperature\" + additional entity");
        System.out.println(yaml);
        check(yaml.contains("entity: sensor.temp\n    title: Temp\n    attribute: current_temperature\n"),
            "oval primary line lacks own entity with attribute current_temperature");
        check(yaml.contains("entity: sensor.temp_outdoor"), "oval lacks the additional entity");
        check(!yaml.contains("attribute: |"), "raw \"|\" leaked into an attribute line");

        // Single label (no additional entities): "|attr" must not become a YAML block scalar either.
        sensor.setAdditionalEntities("");
        yaml = (String) generateYaml.invoke(controller);
        check(yaml.contains("entity: sensor.temp\n    title: Temp\n    attribute: current_temperature\n"),
            "single label lacks attribute current_temperature");
        check(!yaml.contains("attribute: |"), "raw \"|\" leaked into the single label attribute");

        // Only a pipe: no exception, own entity without attribute.
        sensor.setAttribute("|");
        sensor.setAdditionalEntities("sensor.temp_outdoor");
        yaml = (String) generateYaml.invoke(controller);
        check(yaml.contains("entity: sensor.temp\n    title: Temp\n    style:"), "attribute \"|\" should give own entity without attribute");

        sensor.resetToDefaults();
    }

    /* R-1: render reuse decisions (pure static helpers in Controller, no rendering). */
    private static void checkRenderReuse() {
        Long v;
        v = Controller.renderReuseValidSince("abc", "fingerprint=abc\n", 1000L, null);
        check(v != null && v == 1000L, "R-1 same config -> resume");
        check(Controller.renderReuseValidSince("abc", "fingerprint=xyz\n", 1000L, "abc") == null, "R-1 changed config -> new marker");
        v = Controller.renderReuseValidSince("abc", null, 0, "abc");
        check(v != null && v == Controller.RENDER_REUSE_ALL, "R-1 legacy dir migrated");
        check(Controller.renderReuseValidSince("abc", null, 0, "") == null, "R-1 no marker, no legacy -> changed");
        v = Controller.renderReuseValidSince("abc", "fingerprint=abc\r\nreuseOlderImages=true\r\n", 1000L, null);
        check(v != null && v == Controller.RENDER_REUSE_ALL, "R-1 migrated marker");
        check(Controller.canReuseImage(true, true, 1000L, 1000L), "R-1 same tick reused");
        check(!Controller.canReuseImage(true, true, 999L, 1000L), "R-1 older stale");
        check(!Controller.canReuseImage(false, true, 2000L, 1000L), "R-1 checkbox off");
        System.out.println("== Render reuse checks (R-1): OK");
    }

    /* device.xyz: without a selection only a YAML comment, with one an oval of state-labels,
     * and the selection is stored in the Home (survives a new Controller = reopening). */
    private static void checkDeviceGroup(Home home, Controller controller, Method generateYaml, String yaml) throws Exception {
        String key = "com.shmuelzon.HomeAssistantFloorPlan.device.xyz.selectedEntities";
        Entity device = findEntity(controller, "device.xyz");
        check(device.isDeviceGroupWithoutEntities(), "device.xyz should report no entities selected");
        check(yaml.contains("  # device.xyz: no entities selected"), "YAML lacks the no-entities hint for device.xyz");
        check(!yaml.contains("entity: device.xyz"), "device.xyz must not be emitted as an entity");

        device.setSelectedEntities("sensor.xyz_temperature, sensor.xyz_humidity|unit_of_measurement");
        check("sensor.xyz_temperature, sensor.xyz_humidity|unit_of_measurement".equals(home.getProperty(key)),
            "selectedEntities not stored in Home, got " + home.getProperty(key));
        check(!device.isDeviceGroupWithoutEntities(), "device.xyz still reports no entities after setSelectedEntities");

        Controller reopened = new Controller(home);
        String yaml2 = (String) generateYaml.invoke(reopened);
        System.out.println();
        System.out.println("== Entities YAML with device.xyz selection (" + yaml2.length() + " chars)");
        System.out.println(yaml2);
        check(!yaml2.contains("# device.xyz"), "hint still present after selection");
        check(yaml2.contains("entity: sensor.xyz_temperature"), "oval lacks sensor.xyz_temperature");
        check(yaml2.contains("entity: sensor.xyz_humidity\n    title: "), "oval lacks sensor.xyz_humidity");
        check(yaml2.contains("attribute: unit_of_measurement"), "oval lacks the |attribute of the second line");
        check(yaml2.contains("border-radius: 16px"), "no oval (pill) style in YAML");
        check(yaml2.indexOf("entity: sensor.xyz_temperature") < yaml2.indexOf("entity: sensor.xyz_humidity"),
            "first selected entity must be the top line");

        findEntity(reopened, "device.xyz").setSelectedEntities("");
        check(home.getProperty(key) == null, "empty selection should remove the setting");
    }

    private static Entity findEntity(Controller controller, String name) {
        for (Entity e : controller.getOtherEntities())
            if (name.equals(e.getName()))
                return e;
        throw new AssertionError("entity not found: " + name);
    }

    private static void printEntity(Entity e) {
        System.out.println(String.format("  %-40s type=%-6s pieces=%d pos=%s cond=%s tap=%s alwaysOn=%s",
            e.getName(), e.getDisplayType(), e.getPiecesOfFurniture().size(), e.getPosition(),
            e.getDisplayCondition(), e.getTapAction(), e.getAlwaysOn()));
    }

    private static void check(boolean condition, String message) {
        if (!condition)
            throw new AssertionError(message);
    }

    private static Home buildFixtureHome() {
        Home home = new Home();

        CatalogLight catalogLight = new CatalogLight("test#light", "Test light", "", null, null,
            20, 20, 20, 200, true,
            new LightSource[] {new LightSource(0.5f, 0.5f, 0.5f, 0xFFFFFF)},
            null, "smoke", true, (BigDecimal) null, (BigDecimal) null);
        HomeLight light = new HomeLight(catalogLight);
        light.setName("light.test");
        light.setPower(0.5f);
        light.setX(100);
        light.setY(100);
        home.addPieceOfFurniture(light);

        HomePieceOfFurniture sensor = new HomePieceOfFurniture(
            new CatalogPieceOfFurniture("Sensor", null, null, 10, 10, 10, true, false));
        sensor.setName("sensor.temp");
        sensor.setX(300);
        sensor.setY(100);
        home.addPieceOfFurniture(sensor);

        HomePieceOfFurniture door = new HomePieceOfFurniture(
            new CatalogPieceOfFurniture("Door", null, null, 80, 10, 200, true, false));
        door.setName("binary_sensor.door");
        door.setX(200);
        door.setY(300);
        home.addPieceOfFurniture(door);

        // Device group: renders only once entity ids are selected.
        HomePieceOfFurniture device = new HomePieceOfFurniture(
            new CatalogPieceOfFurniture("Device", null, null, 10, 10, 10, true, false));
        device.setName("device.xyz");
        device.setX(400);
        device.setY(300);
        home.addPieceOfFurniture(device);

        // Not an HA entity name, must be ignored.
        HomePieceOfFurniture table = new HomePieceOfFurniture(
            new CatalogPieceOfFurniture("Table", null, null, 100, 100, 75, true, false));
        table.setX(200);
        table.setY(200);
        home.addPieceOfFurniture(table);

        return home;
    }
}
