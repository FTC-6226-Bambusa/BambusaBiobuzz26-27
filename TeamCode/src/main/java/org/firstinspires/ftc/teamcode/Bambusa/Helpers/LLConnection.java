package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.os.SystemClock;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * HTTP client for a Limelight (Raspberry Pi) over the USB Ethernet
 * link, using the Pi's single HTTP/1.1 keep-alive server on
 * {@code CAMERA_PORT} (8080). Each Pi is a USB gadget on a private
 * /28 (LL1: 10.12.194.1, LL2: 10.12.195.1); the hub watchdog adds a
 * matching {@code local_network} route.
 *
 * <p>Connections prefer a registered {@link Network} owning a
 * 10.12.194.x/195.x address and fall back to a plain connection
 * (kernel-routed via the /28 interface). Any {@link IOException}
 * invalidates the cached Network; discovery is throttled to once per
 * {@code DISCOVERY_THROTTLE_MS} (2000 ms) unless invalidated. On
 * success, response streams are closed without {@code disconnect()}
 * so OkHttp's keep-alive pool can reuse the socket; {@code update()}
 * retries once on a stale pooled socket ({@link EOFException}).
 * Subnet changes must be made together with the Pi's
 * {@code udhcpd.conf} and the watchdog MAC table.
 */
public final class LLConnection {
    private final ConnectivityManager connectivityManager;
    private final String host;

    private Network limelightNetwork;
    private String networkLabel = "none";
    private String networkDump = "(not sampled)";

    private long lastDiscoveryMs = 0L;
    private boolean forceRescan = true;

    private boolean connected = false;
    private String lastError = "";

    private int activePipelineId = -1;
    private String activePipelineName = null;

    private byte[] lastImage = null;
    private String lastText = null;
    private double[] lastDoubles = null;

    public LLConnection(Context context) {
        this(context, Settings.LIMELIGHT.NETWORK.LL1_HOST);
    }

    public LLConnection(Context context, String host) {
        this.host = host;
        connectivityManager = (ConnectivityManager) context
                .getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    public String host() {
        return host;
    }

    private String base() {
        return "http://" + host + ":" + Settings.LIMELIGHT.NETWORK.CAMERA_PORT;
    }

    //----------------------------------------------------------------------------------------------
    // Network binding
    //----------------------------------------------------------------------------------------------

    /**
     * Opens a connection bound to the Limelight USB Network when one is
     * registered, otherwise a plain (kernel-routed) connection.
     * Timeouts and caching are set here. Discovery is throttled:
     * re-scan only on first use, after {@link #invalidate()}, or at
     * most once every {@code DISCOVERY_THROTTLE_MS}.
     */
    private HttpURLConnection openHttp(URL url) throws IOException {
        return openHttp(url, Settings.LIMELIGHT.NETWORK.READ_TIMEOUT_MS);
    }

    private HttpURLConnection openHttp(URL url, int readTimeoutMs) throws IOException {
        if (limelightNetwork == null) {
            long now = SystemClock.elapsedRealtime();
            if (forceRescan
                    || now - lastDiscoveryMs >= Settings.LIMELIGHT.NETWORK.DISCOVERY_THROTTLE_MS) {
                limelightNetwork = findLimelightNetwork();
                lastDiscoveryMs = now;
                forceRescan = false;
                refreshDiagnostics();
            }
        }
        HttpURLConnection connection = (HttpURLConnection) (limelightNetwork != null
                ? limelightNetwork.openConnection(url)
                : url.openConnection());
        connection.setConnectTimeout(Settings.LIMELIGHT.NETWORK.CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(readTimeoutMs);
        connection.setUseCaches(false);
        return connection;
    }

    public void invalidate() {
        limelightNetwork = null;
        forceRescan = true;
    }

    public boolean isConnected() {
        return connected;
    }

    /** Last error, or {@code ""}. Never {@code null}. Local getter only. */
    public String getLastError() {
        return lastError == null ? "" : lastError;
    }

    //----------------------------------------------------------------------------------------------
    // Status and control
    //----------------------------------------------------------------------------------------------

    /** {@code GET /ping}; syncs the active pipeline. Does not clear outputs. */
    public boolean ping() {
        HttpResult result;
        try {
            result = getJson(new URL(base() + Settings.LIMELIGHT.ENDPOINTS.PING));
        } catch (IOException e) {
            invalidate();
            connected = false;
            lastError = errorMessage(e);
            return false;
        }
        if (result.code != HttpURLConnection.HTTP_OK) {
            connected = false;
            lastError = "GET " + Settings.LIMELIGHT.ENDPOINTS.PING + " HTTP " + result.code
                    + suffix(result.body);
            return false;
        }
        try {
            JSONObject json = new JSONObject(result.body);
            if (json.has(Settings.LIMELIGHT.JSON.PIPELINE_ID)
                    && !json.isNull(Settings.LIMELIGHT.JSON.PIPELINE_ID)) {
                activePipelineId = json.optInt(Settings.LIMELIGHT.JSON.PIPELINE_ID, -1);
            } else if (json.has(Settings.LIMELIGHT.JSON.PIPELINE_ID)) {
                activePipelineId = -1; // explicit JSON null: no pipeline active
            }
            if (json.has(Settings.LIMELIGHT.JSON.PIPELINE_NAME)) {
                activePipelineName = json.isNull(Settings.LIMELIGHT.JSON.PIPELINE_NAME)
                        ? null
                        : json.optString(Settings.LIMELIGHT.JSON.PIPELINE_NAME, null);
            }
            connected = true;
            lastError = "";
            return true;
        } catch (JSONException e) {
            connected = false;
            lastError = "invalid " + Settings.LIMELIGHT.ENDPOINTS.PING + " response: "
                    + errorMessage(e);
            return false;
        }
    }

    /** {@code POST /camera/enable} with {@code {"enabled":<bool>}}. */
    public boolean setEnabled(boolean enabled) {
        try {
            HttpResult result = sendJson(
                    new URL(base() + Settings.LIMELIGHT.ENDPOINTS.CAMERA_ENABLE),
                    new JSONObject().put(Settings.LIMELIGHT.JSON.ENABLED, enabled).toString());
            if (result.code == HttpURLConnection.HTTP_OK) {
                connected = true;
                lastError = "";
                return true;
            }
            connected = true;
            lastError = "POST " + Settings.LIMELIGHT.ENDPOINTS.CAMERA_ENABLE + " HTTP "
                    + result.code + suffix(result.body);
            return false;
        } catch (IOException | JSONException e) {
            invalidate();
            connected = false;
            lastError = errorMessage(e);
            return false;
        }
    }

    /** {@code POST /led/identify}. */
    public boolean identify() {
        try {
            HttpResult result = sendJson(
                    new URL(base() + Settings.LIMELIGHT.ENDPOINTS.LED_IDENTIFY), "{}");
            if (result.code == HttpURLConnection.HTTP_OK) {
                connected = true;
                lastError = "";
                return true;
            }
            connected = true;
            lastError = "POST " + Settings.LIMELIGHT.ENDPOINTS.LED_IDENTIFY + " HTTP "
                    + result.code + suffix(result.body);
            return false;
        } catch (IOException e) {
            invalidate();
            connected = false;
            lastError = errorMessage(e);
            return false;
        }
    }

    /** {@code POST /pipeline/select} with {@code {"id":N}}; on 200 syncs and clears outputs. */
    public boolean setPipeline(int id) {
        HttpResult result;
        try {
            result = sendJson(
                    new URL(base() + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_SELECT),
                    new JSONObject().put(Settings.LIMELIGHT.JSON.ID, id).toString());
        } catch (IOException | JSONException e) {
            invalidate();
            connected = false;
            lastError = errorMessage(e);
            return false;
        }
        if (result.code != HttpURLConnection.HTTP_OK) {
            connected = true;
            lastError = "POST " + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_SELECT + " HTTP "
                    + result.code + suffix(result.body);
            return false;
        }
        try {
            JSONObject json = new JSONObject(result.body);
            if (json.has(Settings.LIMELIGHT.JSON.ID)
                    && !json.isNull(Settings.LIMELIGHT.JSON.ID)) {
                activePipelineId = json.optInt(Settings.LIMELIGHT.JSON.ID, id);
            } else {
                activePipelineId = id;
            }
            if (json.has(Settings.LIMELIGHT.JSON.NAME)
                    && !json.isNull(Settings.LIMELIGHT.JSON.NAME)) {
                activePipelineName = json.optString(Settings.LIMELIGHT.JSON.NAME, null);
            }
            clearOutputs();
            connected = true;
            lastError = "";
            return true;
        } catch (JSONException e) {
            connected = true;
            lastError = "invalid " + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_SELECT
                    + " response: " + errorMessage(e);
            return false;
        }
    }

    /** {@code POST /pipeline/select} with {@code {"name":"..."}}; null/empty returns false, no I/O. */
    public boolean setPipeline(String name) {
        if (name == null || name.trim().isEmpty()) {
            return false;
        }
        HttpResult result;
        try {
            result = sendJson(
                    new URL(base() + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_SELECT),
                    new JSONObject().put(Settings.LIMELIGHT.JSON.NAME, name).toString());
        } catch (IOException | JSONException e) {
            invalidate();
            connected = false;
            lastError = errorMessage(e);
            return false;
        }
        if (result.code != HttpURLConnection.HTTP_OK) {
            connected = true;
            lastError = "POST " + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_SELECT + " HTTP "
                    + result.code + suffix(result.body);
            return false;
        }
        try {
            JSONObject json = new JSONObject(result.body);
            if (json.has(Settings.LIMELIGHT.JSON.ID)
                    && !json.isNull(Settings.LIMELIGHT.JSON.ID)) {
                activePipelineId = json.optInt(Settings.LIMELIGHT.JSON.ID, activePipelineId);
            }
            activePipelineName = (json.has(Settings.LIMELIGHT.JSON.NAME)
                    && !json.isNull(Settings.LIMELIGHT.JSON.NAME))
                    ? json.optString(Settings.LIMELIGHT.JSON.NAME, name) : name;
            clearOutputs();
            connected = true;
            lastError = "";
            return true;
        } catch (JSONException e) {
            connected = true;
            lastError = "invalid " + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_SELECT
                    + " response: " + errorMessage(e);
            return false;
        }
    }

    public int getPipelineId() {
        return activePipelineId;
    }

    public String getPipelineName() {
        return activePipelineName;
    }

    /** {@code GET /pipelines}; sorted names on 200, {@code new String[0]} on error. */
    public String[] listPipelines() {
        HttpResult result;
        try {
            result = getJson(new URL(base() + Settings.LIMELIGHT.ENDPOINTS.PIPELINES));
        } catch (IOException e) {
            invalidate();
            connected = false;
            lastError = errorMessage(e);
            return new String[0];
        }
        if (result.code != HttpURLConnection.HTTP_OK) {
            connected = true;
            lastError = "GET " + Settings.LIMELIGHT.ENDPOINTS.PIPELINES + " HTTP "
                    + result.code + suffix(result.body);
            return new String[0];
        }
        try {
            JSONObject root = new JSONObject(result.body);
            JSONArray array = root.optJSONArray(Settings.LIMELIGHT.JSON.PIPELINES);
            String[] names = array == null ? new String[0] : new String[array.length()];
            int count = 0;
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    String name = array.optString(i, null);
                    if (name != null) {
                        names[count++] = name;
                    }
                }
            }
            String[] sorted = new String[count];
            System.arraycopy(names, 0, sorted, 0, count);
            Arrays.sort(sorted);
            connected = true;
            lastError = "";
            return sorted;
        } catch (JSONException e) {
            connected = true;
            lastError = "invalid " + Settings.LIMELIGHT.ENDPOINTS.PIPELINES
                    + " response: " + errorMessage(e);
            return new String[0];
        }
    }

    //----------------------------------------------------------------------------------------------
    // Pipeline update (binary protocol)
    //----------------------------------------------------------------------------------------------

    /** {@code POST /pipeline/update} with no input ({@code inputType = 0}, NONE). */
    public boolean update() {
        return updateInternal(0, null, null);
    }

    /** {@code POST /pipeline/update} with a UTF-8 string input ({@code inputType = 1}); null = NONE. */
    public boolean update(String input) {
        if (input == null) {
            return updateInternal(0, null, null);
        }
        return updateInternal(1, input, null);
    }

    /** {@code POST /pipeline/update} with doubles input ({@code inputType = 2}); null = NONE. */
    public boolean update(double... inputs) {
        if (inputs == null) {
            return updateInternal(0, null, null);
        }
        return updateInternal(2, null, inputs);
    }

    private boolean updateInternal(int inputType, String stringInput, double[] doubleInputs) {
        lastImage = null;
        lastText = null;
        lastDoubles = null;

        byte[] request;
        try {
            request = buildUpdateRequest(inputType, stringInput, doubleInputs);
        } catch (IOException e) {
            invalidate();
            connected = false;
            lastError = errorMessage(e);
            return false;
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            HttpURLConnection connection = null;
            try {
                connection = openHttp(new URL(base() + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_UPDATE));
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/octet-stream");
                connection.setFixedLengthStreamingMode(request.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(request);
                }

                int code = connection.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    String detail = readError(connection);
                    connection.disconnect();
                    lastError = "POST " + Settings.LIMELIGHT.ENDPOINTS.PIPELINE_UPDATE
                            + " HTTP " + code + suffix(detail);
                    connected = true;
                    return false;
                }
                // Success: close the stream via try-with-resources only,
                // no disconnect(), so the keep-alive socket is reusable.
                try (DataInputStream input = new DataInputStream(
                        new BufferedInputStream(connection.getInputStream()))) {
                    int flags = input.readUnsignedByte();
                    double[] doubles = null;
                    String text = null;
                    byte[] image = null;
                    if ((flags & 0x01) != 0) {
                        int count = input.readInt();
                        if (count < 0 || count > 1024 * 1024) {
                            throw new IOException("invalid doubles count: " + count);
                        }
                        doubles = new double[count];
                        for (int i = 0; i < count; i++) {
                            doubles[i] = input.readDouble();
                        }
                    }
                    if ((flags & 0x02) != 0) {
                        int length = input.readInt();
                        if (length < 0 || length > 64 * 1024 * 1024) {
                            throw new IOException("invalid text length: " + length);
                        }
                        byte[] bytes = new byte[length];
                        input.readFully(bytes);
                        text = new String(bytes, StandardCharsets.UTF_8);
                    }
                    if ((flags & 0x04) != 0) {
                        int length = input.readInt();
                        if (length < 0 || length > 64 * 1024 * 1024) {
                            throw new IOException("invalid image length: " + length);
                        }
                        image = new byte[length];
                        input.readFully(image);
                    }
                    drain(input); // consume trailing bytes before close
                    lastDoubles = doubles;
                    lastText = text;
                    lastImage = image;
                }
                connected = true;
                lastError = "";
                return true;
            } catch (EOFException e) {
                if (connection != null) {
                    connection.disconnect();
                }
                if (attempt == 0) {
                    // Stale pooled keep-alive socket: retry once.
                    invalidate();
                    continue;
                }
                invalidate();
                connected = false;
                lastError = errorMessage(e);
                return false;
            } catch (IOException e) {
                if (connection != null) {
                    connection.disconnect();
                }
                invalidate();
                connected = false;
                lastError = errorMessage(e);
                return false;
            }
        }
        return false;
    }

    private static byte[] buildUpdateRequest(int inputType, String stringInput, double[] doubleInputs)
            throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeByte(inputType);
            if (inputType == 1) {
                byte[] data = stringInput.getBytes(StandardCharsets.UTF_8);
                output.writeInt(data.length);
                output.write(data);
            } else if (inputType == 2) {
                output.writeInt(doubleInputs.length);
                for (double value : doubleInputs) {
                    output.writeDouble(value);
                }
            }
        }
        return bytes.toByteArray();
    }

    public byte[] getImage() {
        return lastImage;
    }

    public String getText() {
        return lastText;
    }

    public double[] getDoubles() {
        return lastDoubles;
    }

    private void clearOutputs() {
        lastImage = null;
        lastText = null;
        lastDoubles = null;
    }

    //----------------------------------------------------------------------------------------------
    // File download
    //----------------------------------------------------------------------------------------------

    /** Progress callback for {@link #downloadFile}. {@code totalBytes} is -1 when unknown. */
    public interface DownloadProgress {
        void onProgress(long bytesDownloaded, long totalBytes);
    }

    /** Downloads {@code remoteName} from {@code /files/} to {@code destination}. */
    public boolean downloadFile(String remoteName, File destination) {
        return downloadFile(remoteName, destination,
                Settings.LIMELIGHT.NETWORK.DOWNLOAD_READ_TIMEOUT_MS, null);
    }

    /**
     * Streams {@code GET /files/<urlEncodedName>} to
     * {@code <destination>.tmp}, verifies the exact {@code Content-Length}
     * when sent, then renames the temp file onto {@code destination}.
     * The {@code .tmp} file is deleted on error.
     */
    public boolean downloadFile(String remoteName, File destination, int readTimeoutMs,
                                DownloadProgress progress) {
        if (remoteName == null || remoteName.trim().isEmpty() || destination == null) {
            lastError = "downloadFile: missing remote name or destination";
            return false;
        }
        File tmp = new File(destination.getPath() + ".tmp");
        HttpURLConnection connection = null;
        try {
            String encoded = URLEncoder.encode(remoteName, "UTF-8").replace("+", "%20");
            connection = openHttp(new URL(base() + Settings.LIMELIGHT.ENDPOINTS.FILES_PREFIX + encoded),
                    readTimeoutMs);

            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                String detail = readError(connection);
                connection.disconnect();
                connected = true;
                lastError = "GET " + Settings.LIMELIGHT.ENDPOINTS.FILES_PREFIX
                        + encoded + " HTTP " + code + suffix(detail);
                if (tmp.exists()) {
                    tmp.delete();
                }
                return false;
            }
            long total = connection.getContentLengthLong();
            File parent = destination.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            // Success path: closing the streams returns the socket to
            // the keep-alive pool; no disconnect().
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 OutputStream output = new BufferedOutputStream(new FileOutputStream(tmp))) {
                byte[] buffer = new byte[Settings.LIMELIGHT.BUFFER.DOWNLOAD_CHUNK_BYTES];
                long downloaded = 0L;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    downloaded += read;
                    if (progress != null) {
                        progress.onProgress(downloaded, total);
                    }
                }
                output.flush();
            }
            if (total >= 0 && tmp.length() != total) {
                throw new IOException("short download: expected " + total
                        + " bytes, got " + tmp.length());
            }
            if (!tmp.renameTo(destination)) {
                if (destination.exists() && !destination.delete()) {
                    throw new IOException("could not replace existing destination: "
                            + destination.getAbsolutePath());
                }
                if (!tmp.renameTo(destination)) {
                    throw new IOException("could not rename " + tmp.getAbsolutePath()
                            + " to " + destination.getAbsolutePath());
                }
            }
            connected = true;
            lastError = "";
            return true;
        } catch (IOException e) {
            if (connection != null) {
                connection.disconnect();
            }
            invalidate();
            connected = false;
            lastError = "download: " + errorMessage(e);
            if (tmp.exists()) {
                tmp.delete();
            }
            return false;
        }
    }

    //----------------------------------------------------------------------------------------------
    // Diagnostics (telemetry)
    //----------------------------------------------------------------------------------------------

    public String networkLabel() {
        return networkLabel;
    }

    public String networkDump() {
        return networkDump;
    }

    public void refreshDiagnostics() {
        networkDump = describeNetworks();
        networkLabel = limelightNetwork != null
                ? limelightNetwork.toString()
                : "fallback: kernel route via usb0";
    }

    /**
     * First pass prefers the Network owning this instance's host third
     * octet (194 for LL1, 195 for LL2); second pass falls back to
     * either Limelight /28. No transport-based fallback: sending over
     * another Ethernet Network would look like success while talking
     * to the wrong box.
     */
    private Network findLimelightNetwork() {
        if (connectivityManager == null) return null;
        Network[] networks;
        try {
            networks = connectivityManager.getAllNetworks();
        } catch (SecurityException e) {
            return null;
        }
        int preferred = preferredThirdOctet();
        if (preferred != -1) {
            for (Network network : networks) {
                if (hasSubnetOctet(connectivityManager.getLinkProperties(network), preferred)) {
                    return network;
                }
            }
        }
        for (Network network : networks) {
            if (hasLimelightSubnet(connectivityManager.getLinkProperties(network))) {
                return network;
            }
        }
        return null;
    }

    private int preferredThirdOctet() {
        if (host == null) return -1;
        String[] parts = host.split("\\.");
        if (parts.length != 4) return -1;
        try {
            return Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private boolean hasLimelightSubnet(LinkProperties linkProperties) {
        return hasSubnetOctet(linkProperties, Settings.LIMELIGHT.NETWORK.LL1_THIRD_OCTET)
                || hasSubnetOctet(linkProperties, Settings.LIMELIGHT.NETWORK.LL2_THIRD_OCTET);
    }

    private static boolean hasSubnetOctet(LinkProperties linkProperties, int thirdOctet) {
        if (linkProperties == null) return false;
        for (LinkAddress linkAddress : linkProperties.getLinkAddresses()) {
            if (!(linkAddress.getAddress() instanceof Inet4Address)) continue;
            byte[] octets = linkAddress.getAddress().getAddress();
            if ((octets[0] & 0xff) == Settings.LIMELIGHT.NETWORK.FIRST_OCTET
                    && (octets[1] & 0xff) == Settings.LIMELIGHT.NETWORK.SECOND_OCTET
                    && (octets[2] & 0xff) == thirdOctet) {
                return true;
            }
        }
        return false;
    }

    /** One line per registered Network: transport, interface, addrs, gateway, DNS count. */
    public String describeNetworks() {
        if (connectivityManager == null) return "no ConnectivityManager";
        Network[] networks;
        try {
            networks = connectivityManager.getAllNetworks();
        } catch (SecurityException e) {
            return "getAllNetworks: " + e;
        }
        if (networks.length == 0) return "no networks";

        StringBuilder sb = new StringBuilder();
        for (Network network : networks) {
            NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(network);
            LinkProperties linkProperties = connectivityManager.getLinkProperties(network);
            sb.append(transportName(caps)).append(' ');
            if (linkProperties == null) {
                sb.append("no link properties\n");
                continue;
            }
            sb.append(linkProperties.getInterfaceName()).append(" addrs=");
            boolean any = false;
            for (LinkAddress linkAddress : linkProperties.getLinkAddresses()) {
                if (!(linkAddress.getAddress() instanceof Inet4Address)) continue;
                if (any) sb.append(',');
                sb.append(linkAddress.getAddress().getHostAddress())
                        .append('/').append(linkAddress.getPrefixLength());
                any = true;
            }
            if (!any) sb.append("none");

            sb.append(" gw=");
            String gw = "none";
            for (RouteInfo route : linkProperties.getRoutes()) {
                if (route.isDefaultRoute() && route.getGateway() != null) {
                    gw = route.getGateway().getHostAddress();
                    break;
                }
            }
            sb.append(gw);
            sb.append(" dns=").append(linkProperties.getDnsServers().size()).append('\n');
        }
        return sb.toString().trim();
    }

    private static String transportName(NetworkCapabilities caps) {
        if (caps == null) return "unknown";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "ETHERNET";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "WIFI";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "CELLULAR";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN";
        return "other";
    }

    //----------------------------------------------------------------------------------------------
    // HTTP helpers
    //----------------------------------------------------------------------------------------------

    private static final class HttpResult {
        final int code;
        final String body;

        HttpResult(int code, String body) {
            this.code = code;
            this.body = body == null ? "" : body;
        }
    }

    /** {@code GET} returning the response code and drained body; no {@code disconnect()} on 200. */
    private HttpResult getJson(URL url) throws IOException {
        HttpURLConnection connection = openHttp(url);
        try {
            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_OK) {
                try (InputStream input = connection.getInputStream()) {
                    return new HttpResult(code, new String(readAll(input),
                            StandardCharsets.UTF_8).trim());
                }
            }
            String detail = readError(connection);
            connection.disconnect();
            return new HttpResult(code, detail);
        } catch (IOException e) {
            connection.disconnect();
            throw e;
        }
    }

    /** {@code POST} JSON returning the response code and drained body; no {@code disconnect()} on 200. */
    private HttpResult sendJson(URL url, String body) throws IOException {
        HttpURLConnection connection = openHttp(url);
        try {
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(bytes);
            }
            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_OK) {
                try (InputStream input = connection.getInputStream()) {
                    return new HttpResult(code, new String(readAll(input),
                            StandardCharsets.UTF_8).trim());
                }
            }
            String detail = readError(connection);
            connection.disconnect();
            return new HttpResult(code, detail);
        } catch (IOException e) {
            connection.disconnect();
            throw e;
        }
    }

    /** Fully drains the error (or, failing that, input) stream and returns its trimmed text. */
    private static String readError(HttpURLConnection connection) {
        try {
            InputStream error = connection.getErrorStream();
            if (error != null) {
                try (InputStream input = error) {
                    return readAllOrEmpty(input);
                }
            }
            try (InputStream input = connection.getInputStream()) {
                return readAllOrEmpty(input);
            }
        } catch (IOException e) {
            return "";
        }
    }

    /** Reads any remaining bytes from {@code stream} so a pooled socket is reusable. */
    private static void drain(InputStream stream) {
        if (stream == null) return;
        try {
            byte[] buffer = new byte[8192];
            while (stream.read(buffer) != -1) {
                // Discard.
            }
        } catch (IOException e) {
            // Best effort: the stream is about to be closed.
        }
    }

    private static String suffix(String body) {
        return body == null || body.isEmpty() ? "" : ": " + body;
    }

    private static String errorMessage(Exception e) {
        String message = e.getMessage();
        return message == null ? e.getClass().getSimpleName() : message;
    }

    private static byte[] readAll(InputStream stream) throws IOException {
        try (InputStream input = new BufferedInputStream(stream)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream(
                    Settings.LIMELIGHT.BUFFER.READ_ALL_INITIAL_CAPACITY_BYTES);
            byte[] buffer = new byte[Settings.LIMELIGHT.BUFFER.READ_CHUNK_BYTES];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private static String readAllOrEmpty(InputStream stream) {
        if (stream == null) return "";
        try {
            return new String(readAll(stream), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return "";
        }
    }
}
