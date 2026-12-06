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

        if (builtIn) {
            check(lights.size() == 1, "expected 1 light entity, got " + lights.size());
            check(others.size() == 2, "expected 2 other entities, got " + others.size());
            for (String id : new String[] {"light.test", "sensor.temp", "binary_sensor.door"})
                check(yaml.contains(id), "YAML does not mention " + id);
        }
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

        // Not an HA entity name, must be ignored.
        HomePieceOfFurniture table = new HomePieceOfFurniture(
            new CatalogPieceOfFurniture("Table", null, null, 100, 100, 75, true, false));
        table.setX(200);
        table.setY(200);
        home.addPieceOfFurniture(table);

        return home;
    }
}
