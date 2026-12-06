package com.shmuelzon.HomeAssistantFloorPlan;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.lang.InterruptedException;
import java.nio.channels.ClosedByInterruptException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.awt.Desktop;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.imageio.ImageIO;
import javax.media.j3d.Transform3D;
import javax.vecmath.Point2d;
import javax.vecmath.Vector2d;
import javax.vecmath.Vector4d;

import com.eteks.sweethome3d.j3d.AbstractPhotoRenderer;
import com.eteks.sweethome3d.model.Camera;
import com.eteks.sweethome3d.model.Home;
import com.eteks.sweethome3d.viewcontroller.HomeController;
import com.eteks.sweethome3d.model.HomeFurnitureGroup;
import com.eteks.sweethome3d.model.HomeLight;
import com.eteks.sweethome3d.model.HomePieceOfFurniture;
import com.eteks.sweethome3d.model.Room;


public class Controller {
    public enum Property {COMPLETED_RENDERS, NUMBER_OF_RENDERS, RENDER_PREVIEW}
    public enum LightMixingMode {CSS, OVERLAY, FULL}
    public enum Renderer {YAFARAY, SUNFLOW}
    public enum Quality {HIGH, LOW}
    public enum ImageFormat {PNG, JPEG}

    private static final String TRANSPARENT_IMAGE_NAME = "transparent";

    private static final String CONTROLLER_RENDER_WIDTH = "renderWidth";
    private static final String CONTROLLER_RENDER_HEIGHT = "renderHeigh";
    private static final String CONTROLLER_LIGHT_MIXING_MODE = "lightMixingMode";
    private static final String CONTROLLER_SENSITIVTY = "sensitivity";
    private static final String CONTROLLER_RENDERER = "renderer";
    private static final String CONTROLLER_QUALITY = "quality";
    private static final String CONTROLLER_IMAGE_FORMAT = "imageFormat";
    private static final String CONTROLLER_RENDER_TIME = "renderTime";
    private static final String CONTROLLER_BASE_FOLDER_NAME = "baseFolderName";
    private static final String CONTROLLER_OUTPUT_DIRECTORY_NAME = "outputDirectoryName";
    private static final String CONTROLLER_USE_EXISTING_RENDERS = "useExistingRenders";
    private static final String CONTROLLER_HA_URL = "haUrl";
    private static final String CONTROLLER_HA_API_TOKEN = "haApiToken";
    private static final String CONTROLLER_CAMERA_NAME = "cameraName";
    private static final String CONTROLLER_CAMERA_X = "cameraX";
    private static final String CONTROLLER_CAMERA_Y = "cameraY";
    private static final String CONTROLLER_CAMERA_Z = "cameraZ";
    private static final String CONTROLLER_CAMERA_YAW = "cameraYaw";
    private static final String CONTROLLER_CAMERA_PITCH = "cameraPitch";
    private static final String CONTROLLER_CAMERA_FOV = "cameraFieldOfView";
    private static final String CONTROLLER_CAMERA_LENS = "cameraLens";
    /* Legacy (2d6b00e): fingerprint of the last *completed* render, stored in the .sh3d. Since R-1
     * the source of truth is the marker file next to the images (RENDER_FINGERPRINT_FILE_NAME);
     * this key is only read once to migrate output directories that have no marker yet, and is
     * no longer written. Key name is file format - do not rename. */
    private static final String CONTROLLER_LAST_RENDER_FINGERPRINT = "lastRenderFingerprint";
    /* Marker file in the renders directory: which configuration the images in this directory
     * belong to. Its modification time is the moment that configuration took over: images older
     * than the marker are from an earlier configuration and are never reused. */
    static final String RENDER_FINGERPRINT_FILE_NAME = ".render-fingerprint";
    private static final String RENDER_FINGERPRINT_KEY = "fingerprint=";
    private static final String RENDER_REUSE_OLDER_IMAGES_LINE = "reuseOlderImages=true";
    /* validSince value meaning "every existing image is trusted" (migrated legacy directory). */
    static final long RENDER_REUSE_ALL = Long.MIN_VALUE;

    private Home home;
    private Settings settings;
    private Camera camera;
    private List<Entity> lightEntities = new ArrayList<>();
    private List<Entity> otherEntities = new ArrayList<>();
    private List<Entity> otherLevelsEntities = new ArrayList<>();
    private Map<String, List<Entity>> lightsGroups = new HashMap<>();
    private Vector4d cameraPosition;
    private Transform3D perspectiveTransform;
    private PropertyChangeSupport propertyChangeSupport;
    private int numberOfCompletedRenders;
    private AbstractPhotoRenderer photoRenderer;
    private volatile boolean stopRequested = false;
    private int renderWidth;
    private int renderHeight;
    private LightMixingMode lightMixingMode;
    private int sensitivity;
    private Renderer renderer;
    private Quality quality;
    private ImageFormat imageFormat;
    private List<Long> renderDateTimes;
    private String baseFolderName;
    private String outputDirectoryName;
    private String outputRendersDirectoryName;
    private String outputFloorplanDirectoryName;
    private boolean useExistingRenders;
    /* Only during render(): existing images are reused only if modified at or after this time. */
    private long renderReuseValidSince = Long.MAX_VALUE;
    private String haUrl;
    private String haApiToken;
    private List<String> cachedHaEntityIds = new ArrayList<>();
    private String lastDeviceFetchWarning = null;
    private int lastDeviceCount = 0;
    private Scenes scenes;

    private HomeController homeController;

    public Controller(Home home) {
        this(home, null);
    }

    public Controller(Home home, HomeController homeController) {
        this.home = home;
        this.homeController = homeController;
        settings = new Settings(home);
        camera = home.getCamera().clone();
        propertyChangeSupport = new PropertyChangeSupport(this);
        loadDefaultSettings();
        loadEntityCache();
        createHomeAssistantEntities();

        buildLightsGroups();
        buildScenes();
        repositionEntities();
    }

    public void loadDefaultSettings() {
        renderWidth = settings.getInteger(CONTROLLER_RENDER_WIDTH, 1024);
        renderHeight = settings.getInteger(CONTROLLER_RENDER_HEIGHT, 576);
        lightMixingMode = LightMixingMode.valueOf(settings.get(CONTROLLER_LIGHT_MIXING_MODE, LightMixingMode.CSS.name()));
        sensitivity = settings.getInteger(CONTROLLER_SENSITIVTY, 10);
        renderer = Renderer.valueOf(settings.get(CONTROLLER_RENDERER, Renderer.YAFARAY.name()));
        quality = Quality.valueOf(settings.get(CONTROLLER_QUALITY, Quality.HIGH.name()));
        imageFormat = ImageFormat.valueOf(settings.get(CONTROLLER_IMAGE_FORMAT, ImageFormat.PNG.name()));
        renderDateTimes = settings.getListLong(CONTROLLER_RENDER_TIME, Arrays.asList(camera.getTime()));
        baseFolderName = settings.get(CONTROLLER_BASE_FOLDER_NAME, "/local/floorplan");
        outputDirectoryName = settings.get(CONTROLLER_OUTPUT_DIRECTORY_NAME, System.getProperty("user.home"));
        useExistingRenders = settings.getBoolean(CONTROLLER_USE_EXISTING_RENDERS, true);
        haUrl = settings.get(CONTROLLER_HA_URL, "http://homeassistant.local:8123");
        haApiToken = settings.get(CONTROLLER_HA_API_TOKEN, "");
        String savedCameraName = settings.get(CONTROLLER_CAMERA_NAME, null);
        if (savedCameraName != null && !savedCameraName.isEmpty()) {
            for (Camera c : getAvailableCameras()) {
                if (savedCameraName.equals(c.getName())) {
                    camera = c.clone();
                    break;
                }
            }
        }
        // Restore exact saved camera position (overrides current position of named camera)
        String savedLens = settings.get(CONTROLLER_CAMERA_LENS, null);
        if (savedLens != null) {
            try {
                camera.setX(settings.getFloat(CONTROLLER_CAMERA_X, camera.getX()));
                camera.setY(settings.getFloat(CONTROLLER_CAMERA_Y, camera.getY()));
                camera.setZ(settings.getFloat(CONTROLLER_CAMERA_Z, camera.getZ()));
                camera.setYaw(settings.getFloat(CONTROLLER_CAMERA_YAW, camera.getYaw()));
                camera.setPitch(settings.getFloat(CONTROLLER_CAMERA_PITCH, camera.getPitch()));
                camera.setFieldOfView(settings.getFloat(CONTROLLER_CAMERA_FOV, camera.getFieldOfView()));
                camera.setLens(Camera.Lens.valueOf(savedLens));
            } catch (Exception e) {
                // keep camera as-is if saved values are corrupt
            }
        } else {
            // No camera saved yet - save the current camera position
            String name = camera.getName();
            settings.set(CONTROLLER_CAMERA_NAME, name != null ? name : "");
            settings.set(CONTROLLER_CAMERA_X, String.valueOf(camera.getX()));
            settings.set(CONTROLLER_CAMERA_Y, String.valueOf(camera.getY()));
            settings.set(CONTROLLER_CAMERA_Z, String.valueOf(camera.getZ()));
            settings.set(CONTROLLER_CAMERA_YAW, String.valueOf(camera.getYaw()));
            settings.set(CONTROLLER_CAMERA_PITCH, String.valueOf(camera.getPitch()));
            settings.set(CONTROLLER_CAMERA_FOV, String.valueOf(camera.getFieldOfView()));
            settings.set(CONTROLLER_CAMERA_LENS, camera.getLens().name());
        }
        rebuildOutputPaths();
    }

    public List<Camera> getAvailableCameras() {
        List<Camera> cameras = new ArrayList<>();
        cameras.add(home.getTopCamera());
        cameras.add(home.getObserverCamera());
        cameras.addAll(home.getStoredCameras());
        return cameras;
    }

    public Camera getSelectedCamera() {
        return camera;
    }

    public void setSelectedCamera(Camera selectedCamera) {
        camera = selectedCamera.clone();
        String name = selectedCamera.getName();
        settings.set(CONTROLLER_CAMERA_NAME, name != null ? name : "");
        settings.set(CONTROLLER_CAMERA_X, String.valueOf(camera.getX()));
        settings.set(CONTROLLER_CAMERA_Y, String.valueOf(camera.getY()));
        settings.set(CONTROLLER_CAMERA_Z, String.valueOf(camera.getZ()));
        settings.set(CONTROLLER_CAMERA_YAW, String.valueOf(camera.getYaw()));
        settings.set(CONTROLLER_CAMERA_PITCH, String.valueOf(camera.getPitch()));
        settings.set(CONTROLLER_CAMERA_FOV, String.valueOf(camera.getFieldOfView()));
        settings.set(CONTROLLER_CAMERA_LENS, camera.getLens().name());
        rebuildOutputPaths();
        repositionEntities();
        buildScenes();
    }

    /**
     * Sync the plugin camera with the current SweetHome3D 3D view camera.
     */
    public void syncCameraFromHome() {
        Camera currentCamera = home.getCamera();
        camera = currentCamera.clone();

        // Save the synced position
        String name = camera.getName();
        settings.set(CONTROLLER_CAMERA_NAME, name != null ? name : "");
        settings.set(CONTROLLER_CAMERA_X, String.valueOf(camera.getX()));
        settings.set(CONTROLLER_CAMERA_Y, String.valueOf(camera.getY()));
        settings.set(CONTROLLER_CAMERA_Z, String.valueOf(camera.getZ()));
        settings.set(CONTROLLER_CAMERA_YAW, String.valueOf(camera.getYaw()));
        settings.set(CONTROLLER_CAMERA_PITCH, String.valueOf(camera.getPitch()));
        settings.set(CONTROLLER_CAMERA_FOV, String.valueOf(camera.getFieldOfView()));
        settings.set(CONTROLLER_CAMERA_LENS, camera.getLens().name());

        rebuildOutputPaths();
        repositionEntities();
        buildScenes();
    }

    private String getCameraSubfolder() {
        String name = camera.getName();
        if (name == null || name.isEmpty()) return "";
        return name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private String getEffectiveBaseFolder() {
        String sub = getCameraSubfolder();
        String base = sub.isEmpty() ? baseFolderName : baseFolderName + "/" + sub;
        return base + "/floorplan";
    }

    private void rebuildOutputPaths() {
        String sub = getCameraSubfolder();
        String effectiveOutputDir = sub.isEmpty() ? outputDirectoryName
            : outputDirectoryName + File.separator + sub;
        outputRendersDirectoryName = effectiveOutputDir + File.separator + "renders";
        outputFloorplanDirectoryName = effectiveOutputDir + File.separator + "floorplan";
    }

    public void addPropertyChangeListener(Property property, PropertyChangeListener listener) {
        propertyChangeSupport.addPropertyChangeListener(property.name(), listener);
    }

    public void removePropertyChangeListener(Property property, PropertyChangeListener listener) {
        propertyChangeSupport.removePropertyChangeListener(property.name(), listener);
    }

    public List<Entity> getLightEntities() {
        return lightEntities;
    }

    public List<Entity> getOtherEntities() {
        return otherEntities;
    }

    public Map<String, List<Entity>> getLightsGroups() {
        return lightsGroups;
    }

    private int getNumberOfControllableLights(List<Entity> lights) {
        int numberOfControllableLights = 0;

        for (Entity light : lights)
            numberOfControllableLights += light.getAlwaysOn() ? 0 : 1;

        return numberOfControllableLights;
    }

    public int getNumberOfTotalRenders() {
        int numberOfLightRenders = 1;

        if (scenes == null)
            return 0;

        for (List<Entity> groupLights : lightsGroups.values()) {
            numberOfLightRenders += (1 << getNumberOfControllableLights(groupLights)) - 1;
        }
        return numberOfLightRenders * scenes.size();
    }

    public int getRenderHeight() {
        return renderHeight;
    }

    public void setRenderHeight(int renderHeight) {
        this.renderHeight = renderHeight;
        settings.setInteger(CONTROLLER_RENDER_HEIGHT, renderHeight);
        repositionEntities();
    }

    public int getRenderWidth() {
        return renderWidth;
    }

    public void setRenderWidth(int renderWidth) {
        this.renderWidth = renderWidth;
        settings.setInteger(CONTROLLER_RENDER_WIDTH, renderWidth);
        repositionEntities();
    }

    public int getSensitivity() {
        return sensitivity;
    }

    public void setSensitivity(int sensitivity) {
        this.sensitivity = sensitivity;
        settings.setInteger(CONTROLLER_SENSITIVTY, sensitivity);
    }

    public LightMixingMode getLightMixingMode() {
        return lightMixingMode;
    }

    public void setLightMixingMode(LightMixingMode lightMixingMode) {
        int oldNumberOfTotaleRenders = getNumberOfTotalRenders();
        this.lightMixingMode = lightMixingMode;
        buildLightsGroups();
        settings.set(CONTROLLER_LIGHT_MIXING_MODE, lightMixingMode.name());
        propertyChangeSupport.firePropertyChange(Property.NUMBER_OF_RENDERS.name(), oldNumberOfTotaleRenders, getNumberOfTotalRenders());
    }

    public String getBaseFolder() {
        return baseFolderName;
    }

    public void setBaseFolder(String baseFolderName) {
        this.baseFolderName = baseFolderName;
        settings.set(CONTROLLER_BASE_FOLDER_NAME, baseFolderName);
    }

    public String getOutputDirectory() {
        return outputDirectoryName;
    }

    public String getEffectiveOutputDirectory() {
        String sub = getCameraSubfolder();
        return sub.isEmpty() ? outputDirectoryName : outputDirectoryName + File.separator + sub;
    }

    public void setOutputDirectory(String outputDirectoryName) {
        this.outputDirectoryName = outputDirectoryName;
        settings.set(CONTROLLER_OUTPUT_DIRECTORY_NAME, outputDirectoryName);
        rebuildOutputPaths();
    }

    public boolean getUserExistingRenders() {
        return useExistingRenders;
    }

    public void setUserExistingRenders(boolean useExistingRenders) {
        this.useExistingRenders = useExistingRenders;
        settings.setBoolean(CONTROLLER_USE_EXISTING_RENDERS, useExistingRenders);
    }

    public String getHaUrl() {
        return haUrl;
    }

    public void setHaUrl(String haUrl) {
        this.haUrl = haUrl;
        settings.set(CONTROLLER_HA_URL, haUrl);
    }

    public String getHaApiToken() {
        return haApiToken;
    }

    public void setHaApiToken(String haApiToken) {
        this.haApiToken = haApiToken;
        settings.set(CONTROLLER_HA_API_TOKEN, haApiToken);
    }

    /* Cheap liveness/auth check - used to detect a stored token that looks present but was
     * revoked or expired, instead of only discovering that on the next real fetch. Hits the
     * exact same endpoint fetchEntitiesFromHomeAssistant() uses (/api/states, not /api/) so
     * it can never report a different result than the real fetch - e.g. a reverse proxy that
     * caches the mostly-static /api/ root regardless of the Authorization header would make
     * a /api/ check lie. no-cache headers guard against that even on /api/states. */
    public boolean isHaApiTokenValid() {
        if (haUrl == null || haUrl.isEmpty() || haApiToken == null || haApiToken.isEmpty())
            return false;
        try {
            String apiUrl = haUrl.replaceAll("/+$", "") + "/api/states";
            HttpURLConnection connection = (HttpURLConnection) new URL(apiUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Authorization", "Bearer " + haApiToken);
            connection.setRequestProperty("Cache-Control", "no-cache, no-store");
            connection.setRequestProperty("Pragma", "no-cache");
            connection.setUseCaches(false);
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(4000);
            return connection.getResponseCode() == 200;
        } catch (IOException e) {
            return false;
        }
    }

    public List<String> fetchEntitiesFromHomeAssistant() throws IOException {
        String apiUrl = haUrl.replaceAll("/+$", "") + "/api/states";
        HttpURLConnection connection = (HttpURLConnection) new URL(apiUrl).openConnection();
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Authorization", "Bearer " + haApiToken);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(10000);

        int responseCode = connection.getResponseCode();
        if (responseCode != 200)
            throw new IOException("Home Assistant API returned HTTP " + responseCode);

        StringBuilder response = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null)
                response.append(line);
        }

        List<String> entityIds = new ArrayList<>();
        Matcher matcher = Pattern.compile("\"entity_id\"\\s*:\\s*\"([^\"]+)\"").matcher(response.toString());
        while (matcher.find())
            entityIds.add(matcher.group(1));

        Collections.sort(entityIds);

        /* Devices are not states, so pull them separately and expose them as "device.<name>"
         * pseudo entities so they show up in the picker and name matching like everything else. */
        lastDeviceFetchWarning = null;
        lastDeviceCount = 0;
        try {
            List<String> deviceNames = fetchDeviceNamesFromHomeAssistant();
            for (String deviceName : deviceNames)
                entityIds.add("device." + deviceName);
            lastDeviceCount = deviceNames.size();
            if (deviceNames.isEmpty())
                lastDeviceFetchWarning = "No Home Assistant devices were returned by /api/template. "
                    + "Check that the API is enabled and the token has access.";
        } catch (IOException e) {
            /* /api/template may be disabled - devices are optional, keep the state entities */
            lastDeviceFetchWarning = "Could not load devices (/api/template): " + e.getMessage();
        }

        cachedHaEntityIds = entityIds;
        saveEntityCache(entityIds);
        return entityIds;
    }

    public List<String> getCachedHaEntityIds() {
        return cachedHaEntityIds;
    }

    public String getLastDeviceFetchWarning() {
        return lastDeviceFetchWarning;
    }

    public int getLastDeviceCount() {
        return lastDeviceCount;
    }

    /* Renders a Jinja template through Home Assistant's REST API and returns the trimmed result. */
    public String evaluateTemplate(String template) throws IOException {
        String apiUrl = haUrl.replaceAll("/+$", "") + "/api/template";
        HttpURLConnection connection = (HttpURLConnection) new URL(apiUrl).openConnection();
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Authorization", "Bearer " + haApiToken);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(30000);
        connection.setDoOutput(true);

        String body = "{\"template\": \"" + template.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\"}";
        try (OutputStream os = connection.getOutputStream()) {
            os.write(body.getBytes("UTF-8"));
        }

        int responseCode = connection.getResponseCode();
        InputStream stream = responseCode == 200 ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder response = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null)
                    response.append(line).append("\n");
            }
        }
        if (responseCode != 200)
            throw new IOException("Home Assistant /api/template returned HTTP " + responseCode + ": " + response.toString().trim());
        return response.toString().trim();
    }

    /* Lists the display names of every device that has at least one entity.
     * Uses an explicit loop with piped filters (device_id/device_attr are context
     * filters and can misbehave inside map('...')). */
    public List<String> fetchDeviceNamesFromHomeAssistant() throws IOException {
        String template =
            "{% set ns = namespace(names=[]) %}" +
            "{% for eid in states | map(attribute='entity_id') | list %}" +
            "{% set d = eid | device_id %}" +
            "{% if d %}{% set n = d | device_attr('name_by_user') or d | device_attr('name') %}" +
            "{% if n and n not in ns.names %}{% set ns.names = ns.names + [n] %}{% endif %}{% endif %}" +
            "{% endfor %}" +
            "{{ ns.names | join('\\n') }}";
        List<String> names = new ArrayList<>();
        String result = evaluateTemplate(template);
        for (String name : result.split("\\r?\\n")) {
            name = name.trim();
            if (!name.isEmpty() && !names.contains(name))
                names.add(name);
        }
        Collections.sort(names);
        return names;
    }

    /* Resolves a device - given by its device id or its (user) name - to the entity ids that belong to it. */
    public List<String> resolveDeviceEntityIds(String deviceNameOrId) throws IOException {
        String safe = deviceNameOrId.replace("'", "").trim();
        String template =
            "{% set d = device_id('" + safe + "') or '" + safe + "' %}" +
            "{{ device_entities(d) | list | join(',') }}";
        List<String> ids = new ArrayList<>();
        for (String part : evaluateTemplate(template).split(","))
            if (!part.trim().isEmpty())
                ids.add(part.trim());
        Collections.sort(ids);
        return ids;
    }

    public List<String> getHaSelectedEntityIds() {
        Set<String> sh3dDomains = new HashSet<>();
        for (Entity e : lightEntities) {
            String name = e.getName();
            int dot = name.indexOf('.');
            if (dot >= 0) sh3dDomains.add(name.substring(0, dot));
        }
        for (Entity e : otherEntities) {
            String name = e.getName();
            int dot = name.indexOf('.');
            if (dot >= 0) sh3dDomains.add(name.substring(0, dot));
        }
        if (sh3dDomains.isEmpty()) return cachedHaEntityIds;
        return cachedHaEntityIds.stream()
            .filter(id -> {
                int dot = id.indexOf('.');
                String domain = dot >= 0 ? id.substring(0, dot) : id;
                /* always keep devices - they are not tied to a state domain the user placed */
                return domain.equals("device") || sh3dDomains.contains(domain);
            })
            .collect(Collectors.toList());
    }

    private static final String CONTROLLER_HA_ENTITY_CACHE = "haEntityCache";
    private static final String CONTROLLER_HA_ENTITY_CACHE_TIME = "haEntityCacheTime";
    private long haEntityCacheTime = 0;

    /* Control characters (e.g. NUL in HA device names) are illegal in XML 1.0 and
     * make the saved .sh3d unreadable ("Can't parse home XML stream"). */
    private static String stripXmlIllegalChars(String s) {
        return s == null ? "" : s.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F\\uFFFE\\uFFFF]", "");
    }

    private void saveEntityCache(List<String> entityIds) {
        /* newline-separated: device.<name> pseudo entries may contain commas/spaces */
        List<String> sanitized = new ArrayList<>();
        for (String id : entityIds) {
            String clean = stripXmlIllegalChars(id).trim();
            if (!clean.isEmpty())
                sanitized.add(clean);
        }
        settings.set(CONTROLLER_HA_ENTITY_CACHE, String.join("\n", sanitized));
        haEntityCacheTime = System.currentTimeMillis();
        settings.setLong(CONTROLLER_HA_ENTITY_CACHE_TIME, haEntityCacheTime);
    }

    private void loadEntityCache() {
        String cached = stripXmlIllegalChars(settings.get(CONTROLLER_HA_ENTITY_CACHE, ""));
        if (!cached.isEmpty()) {
            String separator = cached.contains("\n") ? "\\r?\\n" : ",";
            cachedHaEntityIds = new ArrayList<>(Arrays.asList(cached.split(separator)));
        }
        haEntityCacheTime = settings.getLong(CONTROLLER_HA_ENTITY_CACHE_TIME, 0);
    }

    public long getHaEntityCacheTime() {
        return haEntityCacheTime;
    }

    public interface OAuthCallback {
        void onSuccess(String accessToken);
        void onError(String message);
    }

    public void startOAuthFlow(OAuthCallback callback) throws IOException, URISyntaxException {
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
            throw new IOException("Opening a browser is not supported on this system");

        String baseUrl = haUrl.replaceAll("/+$", "");

        // HTTPS HA instances (behind reverse proxy) block HTTP localhost redirects → use Long-Lived Token flow instead
        if (baseUrl.startsWith("https://")) {
            Desktop.getDesktop().browse(new URI(baseUrl + "/profile/security"));
            throw new IOException("HTTPS_TOKEN_REQUIRED");
        }

        // Start local server on a random free port
        ServerSocket serverSocket = new ServerSocket(0);
        int port = serverSocket.getLocalPort();
        String clientId = "http://127.0.0.1:" + port + "/";
        String redirectUri = clientId;
        String authUrl = baseUrl + "/auth/authorize?response_type=code&client_id="
            + URLEncoder.encode(clientId, "UTF-8") + "&redirect_uri=" + URLEncoder.encode(redirectUri, "UTF-8");

        // Open browser
        Desktop.getDesktop().browse(new URI(authUrl));

        // Wait for callback in background thread
        new Thread(() -> {
            try {
                serverSocket.setSoTimeout(120000); // 2 minute timeout
                try (Socket socket = serverSocket.accept()) {
                    BufferedReader reader = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                    String requestLine = reader.readLine();

                    // Send success page to browser
                    String html = "<html><body><h2>Success!</h2><p>You can close this tab and return to Sweet Home 3D.</p></body></html>";
                    OutputStream out = socket.getOutputStream();
                    out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: "
                        + html.length() + "\r\nConnection: close\r\n\r\n" + html).getBytes(StandardCharsets.UTF_8));
                    out.flush();

                    // Extract code from request: "GET /?code=XXXX&state=... HTTP/1.1"
                    if (requestLine == null || !requestLine.contains("code="))
                        throw new IOException("No authorization code received");
                    String query = requestLine.split(" ")[1];
                    String code = null;
                    for (String param : query.substring(query.indexOf('?') + 1).split("&")) {
                        String[] kv = param.split("=", 2);
                        if (kv.length == 2 && kv[0].equals("code"))
                            code = URLDecoder.decode(kv[1], "UTF-8");
                    }
                    if (code == null)
                        throw new IOException("Authorization code not found in callback");

                    // Exchange code for token
                    String tokenUrl = baseUrl + "/auth/token";
                    String body = "grant_type=authorization_code&code=" + URLEncoder.encode(code, "UTF-8") + "&client_id=" + URLEncoder.encode(clientId, "UTF-8");
                    HttpURLConnection conn = (HttpURLConnection) new URL(tokenUrl).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                    conn.setDoOutput(true);
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(10000);
                    conn.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));

                    if (conn.getResponseCode() != 200)
                        throw new IOException("Token exchange failed: HTTP " + conn.getResponseCode());

                    StringBuilder response = new StringBuilder();
                    try (BufferedReader r = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null)
                            response.append(line);
                    }

                    Matcher m = Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"")
                        .matcher(response.toString());
                    if (!m.find())
                        throw new IOException("No access_token in response");

                    String accessToken = m.group(1);
                    setHaApiToken(accessToken);
                    callback.onSuccess(accessToken);
                }
            } catch (Exception e) {
                callback.onError(e.getMessage());
            } finally {
                try { serverSocket.close(); } catch (IOException ignored) {}
            }
        }).start();
    }

    public Renderer getRenderer() {
        return renderer;
    }

    public void setRenderer(Renderer renderer) {
        this.renderer = renderer;
        settings.set(CONTROLLER_RENDERER, renderer.name());
    }

    public Quality getQuality() {
        return quality;
    }

    public void setQuality(Quality quality) {
        this.quality = quality;
        settings.set(CONTROLLER_QUALITY, quality.name());
    }

    public ImageFormat getImageFormat() {
        return imageFormat;
    }

    public void setImageFormat(ImageFormat imageFormat) {
        this.imageFormat = imageFormat;
        settings.set(CONTROLLER_IMAGE_FORMAT, imageFormat.name());
    }

    public List<Long> getRenderDateTimes() {
        return renderDateTimes;
    }

    public void setRenderDateTimes(List<Long> renderDateTimes) {
        this.renderDateTimes = renderDateTimes;
        settings.setListLong(CONTROLLER_RENDER_TIME, renderDateTimes);
        buildScenes();
    }

    public void renameEntity(Entity entity, String newName) {
        for (HomePieceOfFurniture piece : entity.getPiecesOfFurniture())
            piece.setName(newName);
    }

    public List<String> findSimilarEntities(String name, int maxResults) {
        if (cachedHaEntityIds.isEmpty()) return new ArrayList<>();
        String nameLower = name.toLowerCase();
        return cachedHaEntityIds.stream()
            .sorted((a, b) -> levenshtein(nameLower, a.toLowerCase()) - levenshtein(nameLower, b.toLowerCase()))
            .limit(maxResults)
            .collect(Collectors.toList());
    }

    private int levenshtein(String a, String b) {
        int[] dp = new int[b.length() + 1];
        for (int i = 0; i <= b.length(); i++) dp[i] = i;
        for (int i = 1; i <= a.length(); i++) {
            int prev = dp[0];
            dp[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int temp = dp[j];
                dp[j] = a.charAt(i-1) == b.charAt(j-1) ? prev :
                    1 + Math.min(prev, Math.min(dp[j], dp[j-1]));
                prev = temp;
            }
        }
        return dp[b.length()];
    }

    public void openFurnitureProperties(Entity entity) {
        if (homeController == null) return;
        home.setSelectedItems(new ArrayList<>(entity.getPiecesOfFurniture()));
        homeController.modifySelectedFurniture();
    }

    public void stop() {
        stopRequested = true;
        if (photoRenderer != null) {
            photoRenderer.stop();
            photoRenderer = null;
        }
    }

    public boolean isProjectEmpty() {
        return home == null || home.getFurniture().isEmpty();
    }

    /* Fingerprints everything that actually affects the rendered 3D images (camera,
     * resolution/format, rendering times, light mixing mode, and which lights/visibility-
     * or open-conditions exist and how they're configured). Overlay-only settings (icon,
     * label, tap actions, position, colors, ...) deliberately do not affect this, since
     * they only change the generated YAML, not the images themselves. */
    private String computeRenderFingerprint() {
        StringBuilder sb = new StringBuilder();
        sb.append("camera:").append(camera.getX()).append(',').append(camera.getY()).append(',')
            .append(camera.getZ()).append(',').append(camera.getYaw()).append(',').append(camera.getPitch())
            .append(',').append(camera.getFieldOfView()).append('\n');
        sb.append("resolution:").append(renderWidth).append('x').append(renderHeight)
            .append(',').append(imageFormat).append('\n');
        sb.append("lightMixingMode:").append(lightMixingMode).append('\n');
        sb.append("renderDateTimes:").append(renderDateTimes).append('\n');

        List<String> lightFingerprints = new ArrayList<>();
        for (Entity light : lightEntities)
            lightFingerprints.add(light.getName() + "|alwaysOn=" + light.getAlwaysOn() + "|rgb=" + light.getIsRgb());
        Collections.sort(lightFingerprints);
        sb.append("lights:").append(lightFingerprints).append('\n');

        List<String> conditionFingerprints = new ArrayList<>();
        for (Entity entity : otherEntities) {
            if (entity.getDisplayFurnitureCondition() != Entity.DisplayFurnitureCondition.ALWAYS)
                conditionFingerprints.add(entity.getName() + "|display=" + entity.getDisplayFurnitureCondition()
                    + "|" + entity.getDisplayFurnitureConditionValue());
            if (entity.getOpenFurnitureCondition() != Entity.OpenFurnitureCondition.ALWAYS)
                conditionFingerprints.add(entity.getName() + "|open=" + entity.getOpenFurnitureCondition()
                    + "|" + entity.getOpenFurnitureConditionValue());
        }
        Collections.sort(conditionFingerprints);
        sb.append("conditions:").append(conditionFingerprints).append('\n');

        try {
            return Utils.bytesToHex(MessageDigest.getInstance("MD5").digest(sb.toString().getBytes("UTF-8")));
        } catch (Exception e) {
            /* Should never happen (MD5/UTF-8 always available) - fall back to forcing a re-render. */
            return null;
        }
    }

    /* Decides, without touching the disk, whether images found in a renders directory may be
     * reused. Pure function so it can be tested without rendering.
     *   currentFingerprint: computeRenderFingerprint() of the current configuration (may be null)
     *   markerContent:      content of RENDER_FINGERPRINT_FILE_NAME, or null if it does not exist
     *   markerMtime:        modification time of the marker (ms), ignored if markerContent is null
     *   legacyFingerprint:  old CONTROLLER_LAST_RENDER_FINGERPRINT setting (may be null/empty)
     * Returns null if the configuration changed (a fresh marker must be written and only images
     * newer than it may be reused), RENDER_REUSE_ALL if every existing image belongs to the current
     * configuration, otherwise the earliest modification time an image must have to be reused. */
    static Long renderReuseValidSince(String currentFingerprint, String markerContent, long markerMtime, String legacyFingerprint) {
        if (currentFingerprint == null)
            return null;
        if (markerContent == null) {
            /* No marker yet: directory rendered by an older plugin version (or new/empty). The old
             * settings key was only written after a complete run, so if it matches, the images on
             * disk are a complete set for this configuration. */
            if (currentFingerprint.equals(legacyFingerprint))
                return RENDER_REUSE_ALL;
            return null;
        }
        String storedFingerprint = null;
        boolean reuseOlderImages = false;
        for (String line : markerContent.split("\\r?\\n")) {
            line = line.trim();
            if (line.startsWith(RENDER_FINGERPRINT_KEY))
                storedFingerprint = line.substring(RENDER_FINGERPRINT_KEY.length());
            else if (line.equals(RENDER_REUSE_OLDER_IMAGES_LINE))
                reuseOlderImages = true;
        }
        if (!currentFingerprint.equals(storedFingerprint))
            return null;
        return reuseOlderImages ? RENDER_REUSE_ALL : markerMtime;
    }

    /* True if an existing image file may be used instead of rendering/computing it again. */
    static boolean canReuseImage(boolean useExistingRenders, boolean fileExists, long fileMtime, long validSince) {
        return useExistingRenders && fileExists && fileMtime >= validSince;
    }

    private boolean canReuseImage(File file) {
        /* Same clock as the marker (Files.getLastModifiedTime): on Java 8/Linux File.lastModified()
         * drops the milliseconds (JDK-8177809), which would make same-second images look stale. */
        if (!file.exists())
            return false;
        long mtime;
        try {
            mtime = Files.getLastModifiedTime(file.toPath()).toMillis();
        } catch (IOException e) {
            return false;
        }
        return canReuseImage(useExistingRenders, true, mtime, renderReuseValidSince);
    }

    private java.nio.file.Path renderFingerprintFile() {
        return Paths.get(outputRendersDirectoryName, RENDER_FINGERPRINT_FILE_NAME);
    }

    /* Reads the marker of the current renders directory and applies renderReuseValidSince(). */
    private Long readRenderReuseValidSince(String currentFingerprint) {
        java.nio.file.Path marker = renderFingerprintFile();
        String content = null;
        long mtime = 0;
        boolean markerUnreadable = false;
        try {
            if (Files.isRegularFile(marker)) {
                content = new String(Files.readAllBytes(marker), StandardCharsets.UTF_8);
                mtime = Files.getLastModifiedTime(marker).toMillis();
            }
        } catch (IOException e) {
            content = null;  /* unreadable marker = treat as changed, never reuse stale images */
            markerUnreadable = true;
        }
        /* The legacy key is only a migration aid for directories without any marker; an existing
         * but unreadable marker must not fall back to it. */
        String legacyFingerprint = (content == null && !markerUnreadable)
            ? settings.get(CONTROLLER_LAST_RENDER_FINGERPRINT, "") : null;
        return renderReuseValidSince(currentFingerprint, content, mtime, legacyFingerprint);
    }

    /* Read-only check the UI can call before rendering starts, to tell the user whether this
     * run will reuse existing renders or force a full re-render, and why. Mirrors the same
     * decision render() makes internally - see computeRenderFingerprint() for exactly what
     * counts as "render-affecting" and renderReuseValidSince() for the decision. */
    public boolean hasRenderAffectingChanges() {
        return readRenderReuseValidSince(computeRenderFingerprint()) == null;
    }

    public void render() throws IOException, InterruptedException {
        stopRequested = false;
        propertyChangeSupport.firePropertyChange(Property.COMPLETED_RENDERS.name(), numberOfCompletedRenders, 0);
        numberOfCompletedRenders = 0;

        try {
            Files.createDirectories(Paths.get(outputRendersDirectoryName));
            Files.createDirectories(Paths.get(outputFloorplanDirectoryName));

            /* Automatic re-render detection (R-1). The marker next to the images records which
             * configuration they belong to; it is written at the *start* of a run, so a run that is
             * stopped or fails can be resumed by the next run with the same configuration ("use
             * existing renders" then skips every image already on disk). If something render-
             * affecting changed, a fresh marker is written and its modification time becomes the
             * cut-off: images older than it are from the old configuration and are re-rendered,
             * even if this run is interrupted half-way and resumed later. The cut-off is the
             * marker's own mtime (set by the same file system clock as the images), so clock skew
             * on network shares does not matter. */
            String currentFingerprint = computeRenderFingerprint();
            Long validSince = readRenderReuseValidSince(currentFingerprint);
            if (validSince == null) {
                java.nio.file.Path marker = renderFingerprintFile();
                Files.write(marker, (RENDER_FINGERPRINT_KEY + (currentFingerprint == null ? "" : currentFingerprint) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
                /* currentFingerprint == null never matches, so nothing will be reused */
                validSince = currentFingerprint == null ? Long.MAX_VALUE : Files.getLastModifiedTime(marker).toMillis();
            } else if (validSince == RENDER_REUSE_ALL && !Files.isRegularFile(renderFingerprintFile())) {
                /* Migrating a directory rendered before R-1: remember that all its images are valid. */
                Files.write(renderFingerprintFile(), (RENDER_FINGERPRINT_KEY + currentFingerprint + "\n"
                    + RENDER_REUSE_OLDER_IMAGES_LINE + "\n").getBytes(StandardCharsets.UTF_8));
            }
            renderReuseValidSince = validSince;

            generateTransparentImage(outputFloorplanDirectoryName + File.separator + TRANSPARENT_IMAGE_NAME + ".png");
            String yaml = String.format(
                "type: picture-elements\n" +
                "image: " + getEffectiveBaseFolder() + "/%s.png?version=%s\n" +
                "elements:\n", TRANSPARENT_IMAGE_NAME, renderHash(TRANSPARENT_IMAGE_NAME, true));
            
            turnOffLightsFromOtherLevels();
            for (Scene scene : scenes) {
                Files.createDirectories(Paths.get(outputRendersDirectoryName + File.separator + scene.getName()));
                Files.createDirectories(Paths.get(outputFloorplanDirectoryName + File.separator + scene.getName()));

                scene.prepare();

                String baseImageName = "base";
                if (!scene.getName().isEmpty())
                    baseImageName = scene.getName() + File.separator + baseImageName;
                BufferedImage baseImage = generateBaseRender(scene, baseImageName);
                yaml += generateLightYaml(scene, Collections.emptyList(), null, baseImageName, false);

                for (String group : lightsGroups.keySet())
                    yaml += generateGroupRenders(scene, group, baseImage);
            }

            yaml += generateEntitiesYaml();

            Files.write(Paths.get(outputDirectoryName + File.separator + "floorplan.yaml"), yaml.getBytes());
        } catch (InterruptedIOException e) {
            throw new InterruptedException();
        } catch (ClosedByInterruptException e) {
            throw new InterruptedException();
        } catch (IOException e) {
            throw e;
        } finally {
            renderReuseValidSince = Long.MAX_VALUE;
            restoreEntityConfiguration();
        }
    }

    private void addEligibleFurnitureToMap(Map<String, List<HomePieceOfFurniture>> furnitureByName, List<HomePieceOfFurniture> lightsFromOtherLevels, List<HomePieceOfFurniture> furnitureList) {
        for (HomePieceOfFurniture piece : furnitureList) {
            if (piece instanceof HomeFurnitureGroup) {
                addEligibleFurnitureToMap(furnitureByName, lightsFromOtherLevels, ((HomeFurnitureGroup)piece).getFurniture());
                continue;
            }
            if (!isHomeAssistantEntity(piece.getName()) || !piece.isVisible())
                continue;
            boolean isLight = piece instanceof HomeLight;
            if (isLight && ((HomeLight)piece).getPower() == 0f)
                continue;
            if (!home.getEnvironment().isAllLevelsVisible() && piece.getLevel() != home.getSelectedLevel()) {
                if (isLight)
                    lightsFromOtherLevels.add(piece);
                continue;
            }
            if (!furnitureByName.containsKey(piece.getName()))
                furnitureByName.put(piece.getName(), new ArrayList<HomePieceOfFurniture>());
            furnitureByName.get(piece.getName()).add(piece);
        }
    }

    private void createHomeAssistantEntities() {
        Map<String, List<HomePieceOfFurniture>> furnitureByName = new HashMap<>();
        List<HomePieceOfFurniture> lightsFromOtherLevels = new ArrayList<>();
        addEligibleFurnitureToMap(furnitureByName, lightsFromOtherLevels, home.getFurniture());

        for (List<HomePieceOfFurniture> pieces : furnitureByName.values()) {
            // Rebuild entity list when furniture is renamed
            for (HomePieceOfFurniture piece : pieces) {
                piece.addPropertyChangeListener("name", new PropertyChangeListener() {
                    public void propertyChange(PropertyChangeEvent ev) {
                        lightEntities.clear();
                        otherEntities.clear();
                        otherLevelsEntities.clear();
                        lightsGroups.clear();
                        createHomeAssistantEntities();
                        buildLightsGroups();
                        buildScenes();
                        repositionEntities();
                        propertyChangeSupport.firePropertyChange(Property.NUMBER_OF_RENDERS.name(), null, getNumberOfTotalRenders());
                    }
                });
            }
            Entity entity = new Entity(settings, pieces);
            entity.addPropertyChangeListener(Entity.Property.POSITION, new PropertyChangeListener() {
                public void propertyChange(PropertyChangeEvent ev) {
                    repositionEntities();
                }
            });
            entity.addPropertyChangeListener(Entity.Property.SCALE, new PropertyChangeListener() {
                public void propertyChange(PropertyChangeEvent ev) {
                    repositionEntities();
                }
            });
            entity.addPropertyChangeListener(Entity.Property.ALWAYS_ON, new PropertyChangeListener() {
                public void propertyChange(PropertyChangeEvent ev) {
                    buildLightsGroups();
                    propertyChangeSupport.firePropertyChange(Property.NUMBER_OF_RENDERS.name(), null, getNumberOfTotalRenders());
                }
            });
            entity.addPropertyChangeListener(Entity.Property.DISPLAY_FURNITURE_CONDITION, new PropertyChangeListener() {
                public void propertyChange(PropertyChangeEvent ev) {
                    buildScenes();
                    propertyChangeSupport.firePropertyChange(Property.NUMBER_OF_RENDERS.name(), null, getNumberOfTotalRenders());
                }
            });
            entity.addPropertyChangeListener(Entity.Property.OPEN_FURNITURE_CONDITION, new PropertyChangeListener() {
                public void propertyChange(PropertyChangeEvent ev) {
                    buildScenes();
                    propertyChangeSupport.firePropertyChange(Property.NUMBER_OF_RENDERS.name(), null, getNumberOfTotalRenders());
                }
            });

            if (entity.getIsLight())
                lightEntities.add(entity);
            else
                otherEntities.add(entity);
        }

        for (HomePieceOfFurniture piece : lightsFromOtherLevels)
            otherLevelsEntities.add(new Entity(settings, Arrays.asList(piece)));
    }

    private void buildLightsGroupsByRoom() {
        List<Room> homeRooms = home.getRooms();

        for (Room room : homeRooms) {
            if (!home.getEnvironment().isAllLevelsVisible() && room.getLevel() != home.getSelectedLevel())
                continue;
            String roomName = room.getName() != null ? room.getName() : room.getId();
            for (Entity entity : lightEntities) {
                HomePieceOfFurniture light = entity.getPiecesOfFurniture().get(0);
                if (room.containsPoint(light.getX(), light.getY(), 0) && room.getLevel() == light.getLevel()) {
                    if (!lightsGroups.containsKey(roomName))
                        lightsGroups.put(roomName, new ArrayList<>());
                    lightsGroups.get(roomName).add(entity);
                }
            }
        }
    }

    private void buildLightsGroupsByLight() {
        for (Entity entity : lightEntities) {
            lightsGroups.put(entity.getName(), new ArrayList<>());
            lightsGroups.get(entity.getName()).add(entity);
        }
    }

    private void buildLightsGroupsByHome() {
        lightsGroups.put("Home", new ArrayList<>());
        for (Entity entity : lightEntities)
            lightsGroups.get("Home").add(entity);
    }

    private void buildLightsGroups() {
        lightsGroups.clear();

        if (lightMixingMode == LightMixingMode.CSS)
            buildLightsGroupsByLight();
        else if (lightMixingMode == LightMixingMode.OVERLAY)
            buildLightsGroupsByRoom();
        else if (lightMixingMode == LightMixingMode.FULL)
            buildLightsGroupsByHome();
    }

    private void buildScenes() {
        int oldNumberOfTotaleRenders = getNumberOfTotalRenders();
        scenes = new Scenes(camera);
        scenes.setRenderingTimes(renderDateTimes);
        scenes.setEntitiesToShowOrHide(otherEntities.stream().filter(entity -> { return entity.getDisplayFurnitureCondition() != Entity.DisplayFurnitureCondition.ALWAYS; }).collect(Collectors.toList()));
        scenes.setEntitiesToOpenOrClose(otherEntities.stream().filter(entity -> { return entity.getOpenFurnitureCondition() != Entity.OpenFurnitureCondition.ALWAYS; }).collect(Collectors.toList()));
        propertyChangeSupport.firePropertyChange(Property.NUMBER_OF_RENDERS.name(), oldNumberOfTotaleRenders, getNumberOfTotalRenders());
    }

    private boolean isHomeAssistantEntity(String name) {
        List<String> sensorPrefixes = Arrays.asList(
            "air_quality.",
            "alarm_control_panel.",
            "assist_satellite.",
            "binary_sensor.",
            "button.",
            "calendar.",
            "camera.",
            "climate.",
            "cover.",
            "device_tracker.",
            "fan.",
            "humidifier.",
            "input_boolean.",
            "input_button.",
            "lawn_mower.",
            "light.",
            "lock.",
            "media_player.",
            "person.",
            "remote.",
            "sensor.",
            "siren.",
            "switch.",
            "sun.",
            "todo.",
            "update.",
            "vacuum.",
            "valve.",
            "water_heater.",
            "weather.",
            "device."
        );

        if (name == null)
            return false;

        return sensorPrefixes.stream().anyMatch(name::startsWith);
    }

    private void build3dProjection() {
        cameraPosition = new Vector4d(camera.getX(), camera.getZ(), camera.getY(), 0);

        Transform3D yawRotation = new Transform3D();
        yawRotation.rotY(camera.getYaw());

        Transform3D pitchRotation = new Transform3D();
        pitchRotation.rotX(-camera.getPitch());

        perspectiveTransform = new Transform3D();
        perspectiveTransform.perspective(camera.getFieldOfView(), (double)renderWidth / renderHeight, 0.1, 100);
        perspectiveTransform.mul(pitchRotation);
        perspectiveTransform.mul(yawRotation);
    }

    private BufferedImage generateBaseRender(Scene scene, String imageName) throws IOException, InterruptedException {
        BufferedImage image = generateImage(new ArrayList<>(), imageName);
        return generateFloorPlanImage(image, image, imageName, false);
    }

    private String getFloorplanImageExtention() {
        if (this.lightMixingMode == LightMixingMode.OVERLAY)
            return "png";
        return this.imageFormat.name().toLowerCase();
    }

    private String generateGroupRenders(Scene scene, String group, BufferedImage baseImage) throws IOException, InterruptedException {
        List<Entity> groupLights = lightsGroups.get(group);

        List<List<Entity>> lightCombinations = getCombinations(groupLights);
        String yaml = "";
        for (List<Entity> onLights : lightCombinations) {
            String imageName = String.join("_", onLights.stream().map(Entity::getName).collect(Collectors.toList()));
            if (!scene.getName().isEmpty())
                imageName = scene.getName() + File.separator + imageName;
            BufferedImage image = generateImage(onLights, imageName);
            Entity firstLight = onLights.get(0);
            boolean createOverlayImage = lightMixingMode == LightMixingMode.OVERLAY || (lightMixingMode == LightMixingMode.CSS && firstLight.getIsRgb());
            BufferedImage floorPlanImage = generateFloorPlanImage(baseImage, image, imageName, createOverlayImage);
            if (firstLight.getIsRgb()) {
                generateRedTintedImage(floorPlanImage, imageName);
                yaml += generateRgbLightYaml(scene, firstLight, imageName);
            }
            else
                yaml += generateLightYaml(scene, groupLights, onLights, imageName);
        }
        return yaml;
    }

    private void generateTransparentImage(String fileName) throws IOException {
        BufferedImage image = new BufferedImage(renderWidth, renderHeight, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0);
        File imageFile = new File(fileName);
        ImageIO.write(image, "png", imageFile);
    }

    private BufferedImage generateImage(List<Entity> onLights, String name) throws IOException, InterruptedException {
        String fileName = outputRendersDirectoryName + File.separator + name + ".png";

        if (stopRequested || Thread.interrupted())
            throw new InterruptedException();
        if (canReuseImage(new File(fileName))) {
            propertyChangeSupport.firePropertyChange(Property.COMPLETED_RENDERS.name(), numberOfCompletedRenders, ++numberOfCompletedRenders);
            return ImageIO.read(Files.newInputStream(Paths.get(fileName)));
        }
        prepareScene(onLights);
        BufferedImage image = renderScene();
        File imageFile = new File(fileName);
        ImageIO.write(image, "png", imageFile);
        propertyChangeSupport.firePropertyChange(Property.COMPLETED_RENDERS.name(), numberOfCompletedRenders, ++numberOfCompletedRenders);
        return image;
    }

    private void prepareScene(List<Entity> onLights) {
        for (Entity light : lightEntities)
            light.setLightPower(onLights.contains(light) || light.getAlwaysOn());
    }

    private BufferedImage renderScene() throws IOException, InterruptedException {
        Map<Renderer, String> rendererToClassName = new HashMap<Renderer, String>() {{
            put(Renderer.SUNFLOW, "com.eteks.sweethome3d.j3d.PhotoRenderer");
            put(Renderer.YAFARAY, "com.eteks.sweethome3d.j3d.YafarayRenderer");
        }};
        photoRenderer = AbstractPhotoRenderer.createInstance(
            rendererToClassName.get(renderer),
            home, null, this.quality == Quality.LOW ? AbstractPhotoRenderer.Quality.LOW : AbstractPhotoRenderer.Quality.HIGH);
        BufferedImage image = new BufferedImage(renderWidth, renderHeight, BufferedImage.TYPE_INT_RGB);
        photoRenderer.render(image, camera, new java.awt.image.ImageObserver() {
            public boolean imageUpdate(java.awt.Image img, int infoflags, int x, int y, int width, int height) {
                propertyChangeSupport.firePropertyChange(Property.RENDER_PREVIEW.name(), null, image);
                return (infoflags & java.awt.image.ImageObserver.ALLBITS) == 0;
            }
        });
        if (photoRenderer != null) {
            photoRenderer.dispose();
            photoRenderer = null;
        }
        if (stopRequested || Thread.interrupted())
            throw new InterruptedException();

        return image;
    }

    private BufferedImage generateFloorPlanImage(BufferedImage baseImage, BufferedImage image, String name, boolean createOverlayImage) throws IOException {
        String imageExtension = createOverlayImage ? "png" : getFloorplanImageExtention();
        File floorPlanFile = new File(outputFloorplanDirectoryName + File.separator + name + "." + imageExtension);

        if (canReuseImage(floorPlanFile)) {
            return ImageIO.read(floorPlanFile);
        }

        if (!createOverlayImage) {
            ImageIO.write(image, imageExtension, floorPlanFile);
            return image;
        }

        BufferedImage overlay = new BufferedImage(baseImage.getWidth(), baseImage.getHeight(), BufferedImage.TYPE_INT_ARGB);

        for(int x = 0; x < baseImage.getWidth(); x++) {
            for(int y = 0; y < baseImage.getHeight(); y++) {
                int diff = pixelDifference(baseImage.getRGB(x, y), image.getRGB(x, y));
                overlay.setRGB(x, y, diff > sensitivity ? image.getRGB(x, y) : 0);
            }
        }

        ImageIO.write(overlay, "png", floorPlanFile);
        return overlay;
    }

    private int pixelDifference(int first, int second) {
        int diff =
            Math.abs((first & 0xff) - (second & 0xff)) +
            Math.abs(((first >> 8) & 0xff) - ((second >> 8) & 0xff)) +
            Math.abs(((first >> 16) & 0xff) - ((second >> 16) & 0xff));
        return diff / 3;
    }

    private BufferedImage generateRedTintedImage(BufferedImage image, String imageName) throws IOException {
        File redTintedFile = new File(outputFloorplanDirectoryName + File.separator + imageName + ".red.png");
        if (canReuseImage(redTintedFile))
            return ImageIO.read(redTintedFile);
        BufferedImage tintedImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);

        for(int x = 0; x < image.getWidth(); x++) {
            for(int y = 0; y < image.getHeight(); y++) {
                int rgb = image.getRGB(x, y);
                if (rgb == 0)
                    continue;
                Color original = new Color(rgb, true);
                float hsb[] = Color.RGBtoHSB(original.getRed(), original.getGreen(), original.getBlue(), null);
                Color redTint = Color.getHSBColor(1.0f, 0.75f, hsb[2]);
                tintedImage.setRGB(x, y, redTint.getRGB());
            }
        }

        ImageIO.write(tintedImage, "png", redTintedFile);
        return tintedImage;
    }

    private String renderHash(String imageName) throws IOException {
        return renderHash(imageName, false);
    }

    private String renderHash(String imageName, boolean forcePng) throws IOException {
        String imageExtension = forcePng ? "png" : getFloorplanImageExtention();
        byte[] content = Files.readAllBytes(Paths.get(outputFloorplanDirectoryName + File.separator + imageName + "." + imageExtension));
        try {
            return Utils.bytesToHex(MessageDigest.getInstance("MD5").digest(content));
        } catch (NoSuchAlgorithmException e) {
            return Long.toString(System.currentTimeMillis() / 1000L);
        }
    }

    private String generateLightYaml(Scene scene, List<Entity> lights, List<Entity> onLights, String imageName) throws IOException {
        return generateLightYaml(scene, lights, onLights, imageName, true);
    }

    private String generateTitle(Scene scene, List<Entity> onLights) {
        List<String> titleParts = onLights != null ?  onLights.stream().map(Entity::getName).collect(Collectors.toList()) : new ArrayList<>(Arrays.asList("Base"));
        titleParts.add(0, scene.getTitle());

        return titleParts.stream().filter(s -> !s.isEmpty()).collect(Collectors.joining(", "));
    }

    private String generateLightYaml(Scene scene, List<Entity> lights, List<Entity> onLights, String imageName, boolean includeMixBlend) throws IOException {
        String conditions = "";
        for (Entity light : lights) {
            conditions += String.format(
                "      - condition: state\n" +
                "        entity: %s\n" +
                "        state: '%s'\n",
                light.getName(), onLights.contains(light) ? "on" : "off");
        }
        conditions += scene.getConditions();
        if (conditions.length() == 0)
            conditions = "      []\n";

        return String.format(
            "  - type: conditional\n" +
            "    title: %s\n" +
            "    conditions:\n%s" +
            "    elements:\n" +
            "      - type: image\n" +
            "        tap_action:\n" +
            "          action: none\n" +
            "        hold_action:\n" +
            "          action: none\n" +
            "        image: " + getEffectiveBaseFolder() + "/%s.%s?version=%s\n" +
            "        filter: none\n" +
            "        style:\n" +
            "          left: 50%%\n" +
            "          top: 50%%\n" +
            "          width: 100%%\n%s",
            generateTitle(scene, onLights), conditions, normalizePath(imageName),
            getFloorplanImageExtention(), renderHash(imageName),
            includeMixBlend && lightMixingMode == LightMixingMode.CSS ? "          mix-blend-mode: lighten\n" : "");
    }

    private String generateRgbLightYaml(Scene scene, Entity light, String imageName) throws IOException {
        String lightName = light.getName();

        return String.format(
            "  - type: conditional\n" +
            "    title: %s\n" +
            "    conditions:\n" +
            "      - condition: state\n" +
            "        entity: %s\n" +
            "        state: 'on'\n%s" +
            "    elements:\n" +
            "      - type: custom:config-template-card\n" +
            "        variables:\n" +
            "          LIGHT_STATE: states['%s'].state\n" +
            "          COLOR_MODE: states['%s'].attributes.color_mode\n" +
            "          LIGHT_COLOR: states['%s'].attributes.hs_color\n" +
            "          BRIGHTNESS: states['%s'].attributes.brightness\n" +
            "          isInColoredMode: colorMode => ['hs', 'rgb', 'rgbw', 'rgbww', 'white', 'xy'].includes(colorMode)\n" +
            "        entities:\n" +
            "          - %s\n" +
            "        element:\n" +
            "          type: image\n" +
            "          image: >-\n" +
            "              ${!isInColoredMode(COLOR_MODE) || (isInColoredMode(COLOR_MODE) && LIGHT_COLOR && LIGHT_COLOR[0] == 0 && LIGHT_COLOR[1] == 0) ?\n" +
            "              '" + getEffectiveBaseFolder() + "/%s.png?version=%s' :\n" +
            "              '" + getEffectiveBaseFolder() + "/%s.png?version=%s' }\n" +
            "        style:\n" +
            "          filter: '${ \"hue-rotate(\" + (isInColoredMode(COLOR_MODE) && LIGHT_COLOR ? LIGHT_COLOR[0] : 0) + \"deg) saturate(\" + (LIGHT_COLOR ? LIGHT_COLOR[1] / 100 : 1) + \")\"}'\n" +
            "          opacity: '${LIGHT_STATE === ''on'' ? (BRIGHTNESS / 255) : ''100''}'\n" +
            "          mix-blend-mode: lighten\n" +
            "          pointer-events: none\n" +
            "          left: 50%%\n" +
            "          top: 50%%\n" +
            "          width: 100%%\n",
            generateTitle(scene, Arrays.asList(light)),
            lightName, scene.getConditions(), lightName, lightName, lightName, lightName, lightName,
            normalizePath(imageName), renderHash(imageName, true), normalizePath(imageName) + ".red", renderHash(imageName + ".red", true));
    }

    private String normalizePath(String fileName) {
        if (File.separator.equals("/"))
            return fileName;
        return fileName.replace('\\', '/');
    }

    private void turnOffLightsFromOtherLevels() {
        otherLevelsEntities.forEach(entity -> entity.setLightPower(false));
    }

    private void restoreEntityConfiguration() {
        Stream.of(lightEntities, otherEntities, otherLevelsEntities).flatMap(Collection::stream)
            .forEach(Entity::restoreConfiguration);
    }

    private void removeAlwaysOnLights(List<Entity> inputList) {
        ListIterator<Entity> iter = inputList.listIterator();

        while (iter.hasNext()) {
            if (iter.next().getAlwaysOn())
                iter.remove();
        }
    }

    public List<List<Entity>> getCombinations(List<Entity> inputSet) {
        List<List<Entity>> combinations = new ArrayList<>();
        List<Entity> inputList = new ArrayList<>(inputSet);

        removeAlwaysOnLights(inputList);
        _getCombinations(inputList, 0, new ArrayList<Entity>(), combinations);

        return combinations;
    }

    private void _getCombinations(List<Entity> inputList, int currentIndex, List<Entity> currentCombination, List<List<Entity>> combinations) {
        if (currentCombination.size() > 0)
            combinations.add(new ArrayList<>(currentCombination));

        for (int i = currentIndex; i < inputList.size(); i++) {
            currentCombination.add(inputList.get(i));
            _getCombinations(inputList, i + 1, currentCombination, combinations);
            currentCombination.remove(currentCombination.size() - 1);
        }
    }

    private Point2d getFurniture2dLocation(HomePieceOfFurniture piece) {
        float levelOffset = piece.getLevel() != null ? piece.getLevel().getElevation() : 0;
        Vector4d objectPosition = new Vector4d(piece.getX(), (((piece.getElevation() * 2) + piece.getHeight()) / 2) + levelOffset, piece.getY(), 0);

        objectPosition.sub(cameraPosition);
        perspectiveTransform.transform(objectPosition);
        objectPosition.scale(1 / objectPosition.w);

        return new Point2d((objectPosition.x * 0.5 + 0.5) * 100.0, (objectPosition.y * 0.5 + 0.5) * 100.0);
    }


    private String generateEntitiesYaml() {
        return Stream.concat(lightEntities.stream(), otherEntities.stream())
            .map(Entity::buildYaml).collect(Collectors.joining());
    }

    private void repositionEntities() {
        build3dProjection();
        calculateEntityPositions();
        moveEntityIconsToAvoidIntersection();
    }

    private void calculateEntityPositions() {
        Stream.concat(lightEntities.stream(), otherEntities.stream())
            .forEach(entity -> {
                Point2d entityCenter = new Point2d();
                for (HomePieceOfFurniture piece : entity.getPiecesOfFurniture())
                    entityCenter.add(getFurniture2dLocation(piece));
                entityCenter.scale(1.0 / entity.getPiecesOfFurniture().size());

                entity.setPosition(entityCenter, false);
            });
    }

    private boolean doStateIconsIntersect(Entity first, Entity second) {
        final int STATE_ICON_DEFAULT_RADIUS = 20;
        final int MARGIN_BETWEEN_ICONS = 10;

        double requiredDistanceBetweenIcons = MARGIN_BETWEEN_ICONS +
            (STATE_ICON_DEFAULT_RADIUS * first.getScale() / 100.0) +
            (STATE_ICON_DEFAULT_RADIUS * second.getScale() / 100.0);

        Point2d firstPositionInPixels = new Point2d(first.getPosition().x / 100.0 * renderWidth, first.getPosition().y / 100 * renderHeight);
        Point2d secondPositionInPixels = new Point2d(second.getPosition().x / 100.0 * renderWidth, second.getPosition().y / 100 * renderHeight);

        double x = Math.pow(firstPositionInPixels.x - secondPositionInPixels.x, 2) + Math.pow(firstPositionInPixels.y - secondPositionInPixels.y, 2);


        return x <= Math.pow(requiredDistanceBetweenIcons, 2);
    }

    private boolean doesStateIconIntersectWithSet(Entity entity, Set<Entity> entities) {
        for (Entity other : entities) {
            if (doStateIconsIntersect(entity, other))
                return true;
        }
        return false;
    }

    private Set<Entity> setWithWhichStateIconIntersects(Entity entity, List<Set<Entity>> entities) {
        for (Set<Entity> set : entities) {
            if (doesStateIconIntersectWithSet(entity, set))
                return set;
        }
        return null;
    }

    private Optional<Entity> stateIconWithWhichStateIconIntersects(Entity entity) {
        return Stream.concat(lightEntities.stream(), otherEntities.stream())
            .filter(other -> {
                if (entity == other)
                    return false;
                return doStateIconsIntersect(entity, other);
            }).findFirst();
    }

    private List<Set<Entity>> findIntersectingStateIcons() {
        List<Set<Entity>> intersectingStateIcons = new ArrayList<Set<Entity>>();

        Stream.concat(lightEntities.stream(), otherEntities.stream())
            .forEach(entity -> {
                Set<Entity> interectingSet = setWithWhichStateIconIntersects(entity, intersectingStateIcons);
                if (interectingSet != null) {
                    interectingSet.add(entity);
                    return;
                }
                Optional<Entity> intersectingStateIcon = stateIconWithWhichStateIconIntersects(entity);
                if (!intersectingStateIcon.isPresent())
                    return;
                Set<Entity> intersectingGroup = new HashSet<Entity>();
                intersectingGroup.add(entity);
                intersectingGroup.add(intersectingStateIcon.get());
                intersectingStateIcons.add(intersectingGroup);
            });

        return intersectingStateIcons;
    }

    private Point2d getCenterOfStateIcons(Set<Entity> entities) {
        Point2d centerPostition = new Point2d();
        for (Entity entity : entities )
            centerPostition.add(entity.getPosition());
        centerPostition.scale(1.0 / entities.size());
        return centerPostition;
    }

    private void separateStateIcons(Set<Entity> entities) {
        final double STEP_SIZE = 2.0;

        Point2d centerPostition = getCenterOfStateIcons(entities);

        for (Entity entity : entities) {
            Vector2d direction = new Vector2d(entity.getPosition().x - centerPostition.x, entity.getPosition().y - centerPostition.y);

            if (direction.length() == 0) {
                double[] randomRepeatableDirection = { entity.getId().hashCode(), entity.getName().hashCode() };
                direction.set(randomRepeatableDirection);
            }

            direction.normalize();
            direction.x = direction.x * (100.0 * (STEP_SIZE / renderWidth));
            direction.y = direction.y * (100.0 * (STEP_SIZE / renderHeight));
            entity.move(direction);
        }
    }

    private void moveEntityIconsToAvoidIntersection() {
        for (int i = 0; i < 100; i++) {
            List<Set<Entity>> intersectingStateIcons = findIntersectingStateIcons();
            if (intersectingStateIcons.size() == 0)
                break;
            for (Set<Entity> set : intersectingStateIcons)
                separateStateIcons(set);
        }
    }
};
