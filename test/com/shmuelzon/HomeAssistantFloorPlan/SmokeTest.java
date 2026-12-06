package com.shmuelzon.HomeAssistantFloorPlan;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.eteks.sweethome3d.io.HomeFileRecorder;
import com.eteks.sweethome3d.model.CatalogDoorOrWindow;
import com.eteks.sweethome3d.model.CatalogLight;
import com.eteks.sweethome3d.model.CatalogPieceOfFurniture;
import com.eteks.sweethome3d.model.Home;
import com.eteks.sweethome3d.model.HomeDoorOrWindow;
import com.eteks.sweethome3d.model.HomeLight;
import com.eteks.sweethome3d.model.HomePieceOfFurniture;
import com.eteks.sweethome3d.model.LightSource;
import com.eteks.sweethome3d.model.Transformation;
import com.eteks.sweethome3d.model.Wall;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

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
        long tf = System.currentTimeMillis();
        String fingerprint = controller.computeRenderFingerprint();
        System.out.println("Render fingerprint " + fingerprint + " computed in " + (System.currentTimeMillis() - tf) + " ms");
        check(fingerprint != null && fingerprint.equals(controller.computeRenderFingerprint()), "R-1b fingerprint not stable for input");
        checkRenderReuse();
        checkLegacyFingerprintMigration();
        checkLegacyKeyOnlyForItsDirectory();
        checkRenderFingerprint();
        checkAtomicImageWrite();
        checkHaTokenStatusAndDeviceCache();
        checkBrokenSettings();
        checkCanBeClosed();
    }

    /* R-8: unparsable stored values must fall back to the default instead of throwing
     * (a NumberFormatException used to keep the plugin dialog from opening). */
    private static void checkBrokenSettings() {
        Home home = new Home();
        Settings settings = new Settings(home);
        String p = "com.shmuelzon.HomeAssistantFloorPlan.";
        home.setProperty(p + "i", "abc");
        home.setProperty(p + "l", "12x");
        home.setProperty(p + "f", "");
        home.setProperty(p + "d", "NaN");
        home.setProperty(p + "list", "1,zwei,3");
        home.setProperty(p + "e", "NO_SUCH_VALUE");
        check(settings.getInteger("i", 7) == 7, "R-8 broken int -> default");
        check(settings.getLong("l", 8L) == 8L, "R-8 broken long -> default");
        check(settings.getFloat("f", 1.5f) == 1.5f, "R-8 empty float -> default");
        check(settings.getDouble("d", -1) == -1, "R-8 NaN double -> default");
        check(settings.getListLong("list", Arrays.asList(5L)).equals(Arrays.asList(5L)), "R-8 broken list -> default");
        check(settings.getEnum("e", Entity.DisplayType.class, Entity.DisplayType.ICON) == Entity.DisplayType.ICON,
            "R-8 broken enum -> default");
        // Valid values (incl. surrounding blanks) still parse; missing keys give the default.
        home.setProperty(p + "i", " 42 ");
        home.setProperty(p + "list", "1, 2");
        home.setProperty(p + "e", "LABEL");
        check(settings.getInteger("i", 7) == 42, "R-8 valid int");
        check(settings.getListLong("list", null).equals(Arrays.asList(1L, 2L)), "R-8 valid list");
        check(settings.getEnum("e", Entity.DisplayType.class, Entity.DisplayType.ICON) == Entity.DisplayType.LABEL, "R-8 valid enum");
        check(settings.getInteger("missing", 3) == 3, "R-8 missing int");

        // An Entity with broken stored opacity/scale/position/display type is still created.
        HomePieceOfFurniture sensor = new HomePieceOfFurniture(
            new CatalogPieceOfFurniture("Sensor", null, null, 10, 10, 10, true, false));
        sensor.setName("sensor.broken");
        home.addPieceOfFurniture(sensor);
        home.setProperty(p + "sensor.broken.opacity", "viel");
        home.setProperty(p + "sensor.broken.scale", "1e3");
        home.setProperty(p + "sensor.broken.leftPosition", "links");
        home.setProperty(p + "sensor.broken.displayType", "KAPUTT");
        Entity e = new Entity(settings, Arrays.asList(sensor));
        check(e.getOpacity() == 100 && e.getScale() == 100, "R-8 entity broken opacity/scale -> 100");
        check(e.getDisplayType() == Entity.DisplayType.LABEL, "R-8 entity broken display type -> default");
        System.out.println("== Broken settings checks (R-8): OK");
    }

    /* R-7: canBeClosed() looks at the live piece (user may edit the model after the dialog
     * opened), but while the plugin itself has closed it for a render it judges the original. */
    private static void checkCanBeClosed() {
        Home home = new Home();
        Settings settings = new Settings(home);
        HomeDoorOrWindow door = newDoor("test#door", "binary_sensor.r7_door");
        home.addPieceOfFurniture(door);
        Entity e = new Entity(settings, Arrays.asList(door));
        check(e.getIsDoorOrWindow(), "R-7 fixture is a door");
        check(!e.canBeClosed(), "R-7 no transformations -> can't be closed");

        Transformation [] opened = {new Transformation("hinge_1",
            new float [][] {{0, 0, 1, 0}, {0, 1, 0, 0}, {-1, 0, 0, 0}})};
        door.setModelTransformations(opened);
        check(e.canBeClosed(), "R-7 transformations added after creation -> live: can be closed");

        // Simulate a render scene: the plugin closes the door by removing the transformations.
        // (Headless the model can't be loaded, so do the removal here like closeDoorOrWindow does.)
        e.setDoorOrWindowState(false);
        check(e.isClosedForRender(), "R-7 closed-for-render flag set");
        door.setModelTransformations(new Transformation [0]);
        check(e.canBeClosed(), "R-7 while closed for render -> judged by original state");
        e.setDoorOrWindowState(false);
        check(door.getModelTransformations() == null || door.getModelTransformations().length == 0, "R-7 second close must not re-snapshot the closed state");
        e.setDoorOrWindowState(true);
        check(!e.isClosedForRender(), "R-7 flag cleared after reopening");
        check(door.getModelTransformations() != null && door.getModelTransformations().length == 1,
            "R-7 reopening restores the original transformations");
        check(e.canBeClosed(), "R-7 after render still closable");

        door.setModelTransformations(null);
        check(!e.canBeClosed(), "R-7 transformations removed by the user -> live: can't be closed");
        e.setDoorOrWindowState(true);
        check(door.getModelTransformations() == null, "R-7 opening an open door must not restore stale state");

        HomeDoorOrWindow openDoor = newDoor("eTeks#openDoor", "binary_sensor.r7_open_door");
        openDoor.setModelTransformations(opened);
        home.addPieceOfFurniture(openDoor);
        check(!new Entity(settings, Arrays.asList(openDoor)).canBeClosed(), "R-7 modelled-open catalog door can't be closed");
        System.out.println("== canBeClosed checks (R-7): OK");
    }

    private static HomeDoorOrWindow newDoor(String catalogId, String name) {
        HomeDoorOrWindow door = new HomeDoorOrWindow(new CatalogDoorOrWindow(catalogId, "Door", null, null, null,
            80, 10, 200, 0, true, 1, 0, new com.eteks.sweethome3d.model.Sash [0], null, "smoke", true, (BigDecimal) null, (BigDecimal) null));
        door.setName(name);
        return door;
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

    /* R-1a: legacy key only for the directory it was written for; pre-R-1b fingerprints migrate once. */
    private static void checkLegacyFingerprintMigration() {
        check(Controller.legacyFingerprintApplies("/data/out", "/data/out"), "R-1a same dir");
        check(Controller.legacyFingerprintApplies("/data/out/", "/data/./out"), "R-1a same dir, other spelling");
        check(!Controller.legacyFingerprintApplies("/data/other", "/data/out"), "R-1a other dir must not migrate");
        check(!Controller.legacyFingerprintApplies("/data/out", null), "R-1a no recorded dir -> no migration");
        check(!Controller.legacyFingerprintApplies("/data/out", ""), "R-1a empty recorded dir -> no migration");

        Long v;
        // Caller passes legacy = null when the directory does not match: nothing reused, no marker migration.
        check(Controller.renderReuseValidSince("new", null, 0, null, "old") == null, "R-1a dir mismatch -> fresh marker");
        // Legacy key (old algorithm) in the right directory: migrated.
        v = Controller.renderReuseValidSince("new", null, 0, "old", "old");
        check(v != null && v == Controller.RENDER_REUSE_ALL, "R-1a legacy key of old algorithm migrates");
        check(Controller.renderReuseValidSince("new", null, 0, "stale", "old") == null, "R-1a stale legacy key");
        // R-1 marker written with the old algorithm: resume from its mtime.
        v = Controller.renderReuseValidSince("new", "fingerprint=old\n", 1234L, null, "old");
        check(v != null && v == 1234L, "R-1b old-algorithm marker resumes");
        check(Controller.renderReuseValidSince("new", "fingerprint=\n", 1234L, null, "") == null, "empty stored fingerprint never matches");
        check("abc".equals(Controller.markerFingerprint("fingerprint=abc\nreuseOlderImages=true\n")), "markerFingerprint");
        check(Controller.combinedValidSince(100L, 200L) == 200L, "combined max");
        check(Controller.combinedValidSince(Controller.RENDER_REUSE_ALL, 200L) == 200L, "combined renders all");
        check(Controller.combinedValidSince(300L, Controller.RENDER_REUSE_ALL) == 300L, "combined floorplan all");
        System.out.println("== Legacy fingerprint migration checks (R-1a): OK");
    }

    /* R-1a end to end: legacy key recorded for the old output directory, ignored in another one. */
    private static void checkLegacyKeyOnlyForItsDirectory() throws Exception {
        String prefix = "com.shmuelzon.HomeAssistantFloorPlan.";
        File base = Files.createTempDirectory("hafp-legacy").toFile();
        String dirA = new File(base, "A").getPath();
        String dirB = new File(base, "B").getPath();
        try {
            Home home = buildFixtureHome();
            home.setProperty(prefix + "outputDirectoryName", dirA);
            Controller c0 = new Controller(home);
            Method legacy = Controller.class.getDeclaredMethod("computeLegacyRenderFingerprint");
            legacy.setAccessible(true);
            home.setProperty(prefix + "lastRenderFingerprint", (String) legacy.invoke(c0));
            check(home.getProperty(prefix + "lastRenderFingerprintOutputDirectory") == null, "no legacy key yet -> nothing recorded");

            Controller c1 = new Controller(home);
            check(dirA.equals(home.getProperty(prefix + "lastRenderFingerprintOutputDirectory")), "R-1a legacy dir not recorded");
            check(!c1.hasRenderAffectingChanges(), "R-1a legacy key should be migrated in its own directory");
            c1.setOutputDirectory(dirB);
            check(c1.hasRenderAffectingChanges(), "R-1a legacy key must not be migrated into another directory");

            // Reopening with B stored must keep A as the legacy directory.
            Controller c2 = new Controller(home);
            check(dirA.equals(home.getProperty(prefix + "lastRenderFingerprintOutputDirectory")), "R-1a legacy dir overwritten");
            check(c2.hasRenderAffectingChanges(), "R-1a legacy key migrated into B after reopening");
        } finally {
            base.delete();
        }
        System.out.println("== Legacy key per directory (R-1a): OK");
    }

    /* R-1b: fingerprint covers renderer, quality, sensitivity (floorplan only) and the home content,
     * and is stable across repeated computation and across the plugin's own render-time changes. */
    private static void checkRenderFingerprint() throws Exception {
        Home home = buildFixtureHome();
        Wall wall = new Wall(0, 0, 500, 0, 10, 250);
        home.addWall(wall);
        Controller c = new Controller(home);

        String fp = c.computeRenderFingerprint();
        check(fp != null && fp.equals(c.computeRenderFingerprint()), "R-1b fingerprint not stable");
        check(Controller.computeHomeContentHash(home).equals(Controller.computeHomeContentHash(home)), "R-1b home hash not stable");
        check(new Controller(home).computeRenderFingerprint().equals(fp), "R-1b fingerprint differs for a second Controller");

        wall.setLeftSideColor(0xFF0000);
        String fpWall = c.computeRenderFingerprint();
        check(!fpWall.equals(fp), "R-1b wall color change not detected");
        wall.setLeftSideColor(null);
        check(c.computeRenderFingerprint().equals(fp), "R-1b reverting the wall color should restore the fingerprint");

        HomePieceOfFurniture table = null;
        for (HomePieceOfFurniture p : home.getFurniture())
            if (p.getName() == null || !p.getName().contains("."))
                table = p;
        check(table != null, "fixture table not found");
        table.setColor(0x00FF00);
        check(!c.computeRenderFingerprint().equals(fp), "R-1b furniture color change not detected");
        table.setColor(null);
        table.setX(table.getX() + 1);
        check(!c.computeRenderFingerprint().equals(fp), "R-1b furniture move not detected");
        table.setX(table.getX() - 1);
        check(c.computeRenderFingerprint().equals(fp), "R-1b fingerprint after revert");

        Controller.Renderer oldRenderer = c.getRenderer();
        c.setRenderer(oldRenderer == Controller.Renderer.SUNFLOW ? Controller.Renderer.YAFARAY : Controller.Renderer.SUNFLOW);
        check(!c.computeRenderFingerprint().equals(fp), "R-1b renderer change not detected");
        c.setRenderer(oldRenderer);
        Controller.Quality oldQuality = c.getQuality();
        c.setQuality(oldQuality == Controller.Quality.HIGH ? Controller.Quality.LOW : Controller.Quality.HIGH);
        check(!c.computeRenderFingerprint().equals(fp), "R-1b quality change not detected");
        c.setQuality(oldQuality);

        String floorplanFp = c.computeFloorplanFingerprint(fp);
        c.setSensitivity(c.getSensitivity() + 5);
        check(c.computeRenderFingerprint().equals(fp), "R-1b sensitivity must not force re-rendering renders/");
        check(!c.computeFloorplanFingerprint(fp).equals(floorplanFp), "R-1b sensitivity change not detected for floorplan/");
        c.setSensitivity(c.getSensitivity() - 5);

        // The plugin switches lights off/on while rendering and restores them afterwards.
        Entity light = c.getLightEntities().get(0);
        light.setLightPower(false);
        java.lang.reflect.Field inProgress = Controller.class.getDeclaredField("renderFingerprintInProgress");
        inProgress.setAccessible(true);
        inProgress.set(c, fp);
        check(c.computeRenderFingerprint().equals(fp), "R-1b fingerprint must be frozen during render()");
        inProgress.set(c, null);
        light.restoreConfiguration();
        check(c.computeRenderFingerprint().equals(fp), "R-1b fingerprint changed after light power restore");
        System.out.println("== Render fingerprint checks (R-1b): OK");
    }

    /* R-1c: images are written via a temp file and renamed; temp files never count as images. */
    private static void checkAtomicImageWrite() throws Exception {
        File dir = Files.createTempDirectory("hafp-smoke").toFile();
        try {
            File target = new File(dir, "base.png");
            File partial = Controller.partialFileFor(target);
            check(!partial.getName().equals(target.getName()) && partial.getParentFile().equals(target.getAbsoluteFile().getParentFile()),
                "R-1c temp file must be a different name in the same directory");

            BufferedImage image = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);
            Controller.writeImageAtomically(image, "png", target);
            check(target.isFile() && !partial.exists(), "R-1c image not moved into place");
            check(javax.imageio.ImageIO.read(target).getWidth() == 4, "R-1c written image unreadable");

            // Overwrite an existing image.
            Controller.writeImageAtomically(new BufferedImage(6, 3, BufferedImage.TYPE_INT_RGB), "png", target);
            check(javax.imageio.ImageIO.read(target).getWidth() == 6, "R-1c existing image not replaced");

            // A half-written temp file left by an aborted run is not the image and is replaced next time.
            File other = new File(dir, "light.png");
            Files.write(Controller.partialFileFor(other).toPath(), new byte[] {(byte) 0x89, 'P', 'N'});
            check(!other.exists(), "R-1c a temp file must not appear as the final image");
            Controller.writeImageAtomically(image, "png", other);
            check(other.isFile() && !Controller.partialFileFor(other).exists(), "R-1c left-over temp file not replaced");

            // Unknown format: exception, nothing left behind.
            File bad = new File(dir, "bad.xyz");
            boolean threw = false;
            try {
                Controller.writeImageAtomically(image, "no-such-format", bad);
            } catch (IOException e) {
                threw = true;
            }
            check(threw && !bad.exists() && !Controller.partialFileFor(bad).exists(), "R-1c failed write must leave nothing");

            File yaml = new File(dir, "floorplan.yaml");
            Controller.writeBytesAtomically("a: 1\n".getBytes(StandardCharsets.UTF_8), yaml);
            check("a: 1\n".equals(new String(Files.readAllBytes(yaml.toPath()), StandardCharsets.UTF_8)), "R-1c yaml write");
        } finally {
            File[] files = dir.listFiles();
            if (files != null)
                for (File f : files)
                    f.delete();
            dir.delete();
        }
        System.out.println("== Atomic image write checks (R-1c): OK");
    }

    /* R-3 + R-5 against a local fake HA on 127.0.0.1 (never a real Home Assistant). */
    private static void checkHaTokenStatusAndDeviceCache() throws Exception {
        final AtomicInteger templateCalls = new AtomicInteger();
        final int[] templateStatus = {500};
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/states", (HttpExchange ex) -> {
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            int code = "Bearer good".equals(auth) ? 200 : "Bearer forbidden".equals(auth) ? 403
                : "Bearer broken".equals(auth) ? 500 : 401;
            respond(ex, code, code == 200 ? "[{\"entity_id\": \"light.a\"}, {\"entity_id\": \"sensor.b\"}]" : "{}");
        });
        server.createContext("/api/template", (HttpExchange ex) -> {
            templateCalls.incrementAndGet();
            respond(ex, templateStatus[0], templateStatus[0] == 200 ? "Lamp\nThermo\n" : "template disabled");
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            check(Controller.checkHaApiToken(url, "good", 3000) == Controller.HaTokenStatus.OK, "R-3 200 -> OK");
            check(Controller.checkHaApiToken(url + "/", "good", 3000) == Controller.HaTokenStatus.OK, "R-3 trailing slash");
            check(Controller.checkHaApiToken(url, "bad", 3000) == Controller.HaTokenStatus.UNAUTHORIZED, "R-3 401 -> UNAUTHORIZED");
            check(Controller.checkHaApiToken(url, "forbidden", 3000) == Controller.HaTokenStatus.UNAUTHORIZED, "R-3 403 -> UNAUTHORIZED");
            check(Controller.checkHaApiToken(url, "broken", 3000) == Controller.HaTokenStatus.UNREACHABLE, "R-3 500 -> UNREACHABLE");
            check(Controller.checkHaApiToken(url, "", 3000) == Controller.HaTokenStatus.UNAUTHORIZED, "R-3 empty token -> UNAUTHORIZED");
            check(Controller.checkHaApiToken(url, null, 3000) == Controller.HaTokenStatus.UNAUTHORIZED, "R-3 no token -> UNAUTHORIZED");
            check(Controller.checkHaApiToken("not a url", "good", 3000) == Controller.HaTokenStatus.UNREACHABLE, "R-3 invalid URL");
            check(Controller.checkHaApiToken("ftp://127.0.0.1", "good", 3000) == Controller.HaTokenStatus.UNREACHABLE, "R-3 non-HTTP URL");
            check(Controller.checkHaApiToken("", "good", 3000) == Controller.HaTokenStatus.UNREACHABLE, "R-3 empty URL");
            int closedPort;
            try (ServerSocket s = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
                closedPort = s.getLocalPort();
            }
            check(Controller.checkHaApiToken("http://127.0.0.1:" + closedPort, "good", 3000) == Controller.HaTokenStatus.UNREACHABLE,
                "R-3 connection refused -> UNREACHABLE");
            check(Controller.haTokenStatusForResponseCode(204) == Controller.HaTokenStatus.OK, "R-3 2xx");
            check(Controller.haTokenStatusForResponseCode(302) == Controller.HaTokenStatus.UNREACHABLE, "R-3 3xx");

            Controller c = new Controller(buildFixtureHome());
            c.setHaUrl(url);
            c.setHaApiToken("good");
            check(c.checkHaApiToken() == Controller.HaTokenStatus.OK && c.isHaApiTokenValid(), "R-3 instance check");

            // R-5: failing /api/template is tried once per session, warning shown once.
            List<String> ids = c.fetchEntitiesFromHomeAssistant();
            check(ids.contains("light.a") && templateCalls.get() == 1, "R-5 first fetch loads devices once");
            check(c.getLastDeviceFetchWarning() != null, "R-5 first failure gives a warning");
            check(c.getDeviceFetchStatus() != null && c.getDeviceFetchStatus().contains("/api/template"), "R-5 status text");
            c.fetchEntitiesFromHomeAssistant();
            check(templateCalls.get() == 1, "R-5 second fetch must not call /api/template again");
            check(c.getLastDeviceFetchWarning() == null, "R-5 warning must not repeat");
            check(c.getDeviceFetchStatus().contains("not retried"), "R-5 status mentions no retry");

            // Explicit refresh retries; successful result is cached and reused.
            templateStatus[0] = 200;
            ids = c.fetchEntitiesFromHomeAssistant(true);
            check(templateCalls.get() == 2 && ids.contains("device.Lamp") && c.getLastDeviceCount() == 2, "R-5 refresh loads devices");
            check(c.getLastDeviceFetchWarning() == null, "R-5 success has no warning");
            ids = c.fetchEntitiesFromHomeAssistant();
            check(templateCalls.get() == 2 && ids.contains("device.Thermo") && c.getLastDeviceCount() == 2, "R-5 cached devices reused");
            check(c.getDeviceFetchStatus().contains("cached"), "R-5 status says cached");

            // Another token may see other devices: cache reset.
            c.setHaApiToken("bad");
            c.setHaApiToken("good");
            c.fetchEntitiesFromHomeAssistant();
            check(templateCalls.get() == 3, "R-5 token change reloads devices");
        } finally {
            server.stop(0);
        }
        System.out.println("== HA token status (R-3) and device cache (R-5) checks: OK");
    }

    private static void respond(HttpExchange ex, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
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
