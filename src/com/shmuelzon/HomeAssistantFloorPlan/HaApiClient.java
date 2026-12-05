package com.shmuelzon.HomeAssistantFloorPlan;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Fork feature "HaApiClient": everything that talks to the Home Assistant REST API.
 *
 * - HA URL + API token (persisted in the project settings)
 * - OAuth2 login flow (local callback server) for HTTP instances
 * - Login hardening: token liveness check against /api/states
 * - REST entity loader (/api/states) incl. device.* pseudo entities (/api/template)
 * - Entity cache persisted in the project, timestamp of the last fetch
 * - Device fetching/resolution and fuzzy "did you mean" matching on the cache
 *
 * Kept out of Controller so upstream merges of Controller.java don't collide with it;
 * Controller only owns one instance (see Controller.getHaApiClient()).
 */
public class HaApiClient {
    private static final String CONTROLLER_HA_URL = "haUrl";
    private static final String CONTROLLER_HA_API_TOKEN = "haApiToken";
    private static final String CONTROLLER_HA_ENTITY_CACHE = "haEntityCache";
    private static final String CONTROLLER_HA_ENTITY_CACHE_TIME = "haEntityCacheTime";

    private final Settings settings;
    private String haUrl;
    private String haApiToken;
    private List<String> cachedHaEntityIds = new ArrayList<>();
    private String lastDeviceFetchWarning = null;
    private int lastDeviceCount = 0;
    private long haEntityCacheTime = 0;

    public interface OAuthCallback {
        void onSuccess(String accessToken);
        void onError(String message);
    }

    public HaApiClient(Settings settings) {
        this.settings = settings;
        haUrl = settings.get(CONTROLLER_HA_URL, "http://homeassistant.local:8123");
        haApiToken = settings.get(CONTROLLER_HA_API_TOKEN, "");
        loadEntityCache();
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

    /* Cached HA entity ids limited to the domains that are placed in the project
     * (lightEntities + otherEntities of the Controller). */
    public List<String> getHaSelectedEntityIds(Collection<Entity> lightEntities, Collection<Entity> otherEntities) {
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

    /* Control characters (e.g. NUL in HA device names) are illegal in XML 1.0 and
     * make the saved .sh3d unreadable ("Can't parse home XML stream").
     * null stays null - used as the hook in Settings.set(). */
    public static String removeXmlIllegalChars(String s) {
        return s == null ? null : s.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F\\uFFFE\\uFFFF]", "");
    }

    private static String stripXmlIllegalChars(String s) {
        return s == null ? "" : removeXmlIllegalChars(s);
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
}
