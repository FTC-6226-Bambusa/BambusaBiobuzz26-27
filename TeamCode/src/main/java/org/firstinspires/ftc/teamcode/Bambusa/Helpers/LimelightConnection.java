package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

/**
 * HTTP client for a Limelight (Raspberry Pi) over the USB Ethernet link.
 * This is the single place in the robot code that knows how to reach a
 * Limelight; every OpMode that talks to one goes through here.
 *
 * <p><b>Physical picture.</b> The hub is the USB <i>host</i>; each
 * Limelight is a USB <i>gadget</i> (NCM Ethernet over USB-C) running
 * Raspberry Pi OS. There is no router or switch: the Pi's DHCP server
 * hands the hub an address on a private /28, and the hub's
 * {@code /system/bin/usb-bringup.sh} watchdog keeps the interface up
 * with a matching {@code local_network} route. Limelight 1 is
 * {@code Settings.LIMELIGHT.NETWORK.LL1_HOST} (hub
 * {@code 10.12.194.2/28}); Limelight 2 is
 * {@code Settings.LIMELIGHT.NETWORK.LL2_HOST} (hub
 * {@code 10.12.195.2/28}). The
 * watchdog script is kept in this repo under
 * {@code docs/limelight-usb-watchdog/}.
 *
 * <p><b>What lives on each Pi.</b> Two small HTTP servers, both reached
 * through this class:
 * <ul>
 *   <li>{@code :8080} — {@code camstream.py}: the camera. {@code /snapshot}
 *       returns the latest JPEG; {@code /record/*} controls MJPEG
 *       recording and file downloads.</li>
 *   <li>{@code :8090} — {@code reporter.py}: storage only. {@code POST
 *       /report} appends a brightness measurement to that Pi's
 *       {@code light-percentage.jsonl}; {@code /health} and {@code /last}
 *       are read-only views of the same data.</li>
 * </ul>
 *
 * <p><b>Why this class exists at all.</b> On this hub build Android's
 * EthernetService never registers the USB interfaces as {@link Network}s,
 * so the usual {@link Network#openConnection(URL)} fast path almost
 * never fires. {@link #openConnection(URL)} therefore tries a Network
 * owning a {@code 10.12.194.x} or {@code 10.12.195.x} address first,
 * and falls back to a plain {@link URL#openConnection()}. The fallback
 * still reaches the Limelight because the kernel routes it via the only
 * interface owning that /28 — provided the route also exists in the
 * {@code local_network} table that app sockets are marked into (the
 * watchdog adds it). The Driver Station Wi-Fi link is untouched either
 * way.
 *
 * <p><b>Redesign notes.</b> If you change a subnet, change three things
 * together: the Pi's {@code usb-ethernet.service} / {@code udhcpd.conf},
 * the watchdog's MAC table, and {@code Settings.LIMELIGHT.NETWORK} (plus
 * {@link #hasLimelightSubnet}). Ports are fixed by the Pi services, not
 * by this class. The timeouts in {@code LimelightSettings} are
 * deliberately short: a dead Limelight must fail fast so an OpMode can
 * move on to the other one.
 */
public final class LimelightConnection {
    // All hosts, ports, timeouts and other tunables live in
    // Settings.LIMELIGHT (Config/LimelightSettings.java).

    private final ConnectivityManager connectivityManager;
    private final String host;

    private Network limelightNetwork;
    private String networkLabel = "none";
    private String networkDump = "(not sampled)";

    /** Targets Limelight 1 ({@code Settings.LIMELIGHT.NETWORK.LL1_HOST}). */
    public LimelightConnection(Context context) {
        this(context, Settings.LIMELIGHT.NETWORK.LL1_HOST);
    }

    /** Targets the Limelight at {@code host} (e.g. {@code Settings.LIMELIGHT.NETWORK.LL2_HOST}). */
    public LimelightConnection(Context context, String host) {
        this.host = host;
        connectivityManager = (ConnectivityManager) context
                .getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    /** This instance's target Limelight host. */
    public String host() {
        return host;
    }

    /** {@code http://<host>:<camera port>} — camstream snapshot endpoint. */
    public String cameraBase() {
        return "http://" + host + ":" + Settings.LIMELIGHT.NETWORK.CAMERA_PORT;
    }

    /** {@code http://<host>:<reporter port>} — reporter endpoint. */
    public String reporterBase() {
        return "http://" + host + ":" + Settings.LIMELIGHT.NETWORK.REPORTER_PORT;
    }

    //----------------------------------------------------------------------------------------------
    // Connection handling
    //----------------------------------------------------------------------------------------------

    /**
     * Opens a connection to {@code url}, bound to the Limelight USB
     * Ethernet Network when Android has registered one, otherwise a plain
     * connection (kernel routes via usb0; see class javadoc).
     */
    public HttpURLConnection openConnection(URL url) throws IOException {
        // Resolve the Network once and cache it; invalidate() drops the
        // cache after a replug or DHCP change so the next call re-checks.
        // A plain connection is safe here: the kernel can only route a
        // 10.12.194.x/195.x packet out the one interface owning the /28.
        if (limelightNetwork == null) {
            limelightNetwork = findLimelightNetwork();
            refreshDiagnostics();
        }
        return (HttpURLConnection) (limelightNetwork != null
                ? limelightNetwork.openConnection(url)
                : url.openConnection());
    }

    /** Drops the cached Network so the next call re-resolves it (replug/DHCP change). */
    public void invalidate() {
        limelightNetwork = null;
    }

    /** GETs {@code url} and returns the body, requiring HTTP 200. */
    public byte[] getBytes(URL url) throws IOException {
        HttpURLConnection connection = openConnection(url);
        try {
            // Never cache: a "snapshot" must be the newest frame, and
            // Connection: close avoids keep-alive confusion on this
            // old Android HTTP stack.
            connection.setConnectTimeout(Settings.LIMELIGHT.NETWORK.CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(Settings.LIMELIGHT.NETWORK.READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Connection", "close");

            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("GET " + url + " HTTP " + code);
            }
            return readAll(connection.getInputStream());
        } finally {
            connection.disconnect();
        }
    }

    /** POSTs a JSON body to {@code url}, requiring a 2xx response. */
    public void postJson(URL url, String body) throws IOException {
        HttpURLConnection connection = openConnection(url);
        try {
            connection.setConnectTimeout(Settings.LIMELIGHT.NETWORK.CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(Settings.LIMELIGHT.NETWORK.READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Connection", "close");

            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            // Declare the exact length up front: the Pi reads precisely
            // this many bytes, so nothing can hang waiting for a chunk
            // terminator.
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(bytes);
            }

            int code = connection.getResponseCode();
            if (code / 100 != 2) {
                String detail = readAllOrEmpty(connection.getErrorStream());
                throw new IOException("POST " + url + " HTTP " + code
                        + (detail.isEmpty() ? "" : ": " + detail));
            }
            readAllOrEmpty(connection.getInputStream());
        } finally {
            connection.disconnect();
        }
    }

    /** POSTs a JSON body to {@code url}, requiring a 2xx response, and returns the response body. */
    public String postJsonForBody(URL url, String body) throws IOException {
        HttpURLConnection connection = openConnection(url);
        try {
            connection.setConnectTimeout(Settings.LIMELIGHT.NETWORK.CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(Settings.LIMELIGHT.NETWORK.READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Connection", "close");

            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(bytes);
            }

            int code = connection.getResponseCode();
            if (code / 100 != 2) {
                String detail = readAllOrEmpty(connection.getErrorStream());
                throw new IOException("POST " + url + " HTTP " + code
                        + (detail.isEmpty() ? "" : ": " + detail));
            }
            // Return the body (e.g. {"file": "rec-...mjpg"}) for the
            // caller to parse; postJson discards it instead.
            return new String(readAll(connection.getInputStream()), StandardCharsets.UTF_8).trim();
        } finally {
            connection.disconnect();
        }
    }

    /** Progress callback for {@link #downloadToFile}; {@code totalBytes} is -1 when unknown. */
    public interface DownloadProgress {
        void onProgress(long bytesDownloaded, long totalBytes);
    }

    /**
     * Streams a GET of {@code url} directly to {@code destination} (no
     * whole-file in-memory buffering), requiring HTTP 200 and, when the
     * server sends Content-Length, an exact byte count. Uses a longer
     * read timeout than {@link #getBytes} because large files trickle
     * over the USB link.
     */
    public void downloadToFile(URL url, File destination, int readTimeoutMs,
                               DownloadProgress progress) throws IOException {
        HttpURLConnection connection = openConnection(url);
        try {
            connection.setConnectTimeout(Settings.LIMELIGHT.NETWORK.CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(readTimeoutMs);
            connection.setUseCaches(false);
            connection.setRequestProperty("Connection", "close");

            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("GET " + url + " HTTP " + code);
            }
            long total = connection.getContentLengthLong();
            File parent = destination.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            // Stream to disk instead of buffering: a long recording can
            // be gigabytes, and holding it in RAM would OOM the hub.
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 OutputStream output = new BufferedOutputStream(new FileOutputStream(destination))) {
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
            // A short file means the link dropped mid-download; fail
            // loudly instead of leaving a corrupt .mjpg behind.
            if (total >= 0 && destination.length() != total) {
                throw new IOException("short download: expected " + total
                        + " bytes, got " + destination.length());
            }
        } finally {
            connection.disconnect();
        }
    }

    //----------------------------------------------------------------------------------------------
    // Diagnostics (telemetry)
    //----------------------------------------------------------------------------------------------

    /** Human-readable label for the current connection mode. */
    public String networkLabel() {
        return networkLabel;
    }

    /** One line per Network Android has registered (see {@link #describeNetworks()}). */
    public String networkDump() {
        return networkDump;
    }

    /** Recomputes {@link #networkDump()} and {@link #networkLabel()}. */
    public void refreshDiagnostics() {
        networkDump = describeNetworks();
        networkLabel = limelightNetwork != null
                ? limelightNetwork.toString()
                : "fallback: kernel route via usb0";
    }

    /**
     * Only a Network that actually owns a 10.12.194.x or 10.12.195.x
     * address will do. There is deliberately no transport-based fallback
     * here: sending requests over some other Ethernet network would look
     * like success while talking to the wrong box.
     */
    private Network findLimelightNetwork() {
        if (connectivityManager == null) return null;
        Network[] networks;
        try {
            networks = connectivityManager.getAllNetworks();
        } catch (SecurityException e) {
            return null;
        }
        for (Network network : networks) {
            LinkProperties linkProperties = connectivityManager.getLinkProperties(network);
            if (linkProperties != null && hasLimelightSubnet(linkProperties)) {
                return network;
            }
        }
        return null;
    }

    /**
     * One line per Network Android has registered: transport, interface,
     * IPv4 addresses, default gateway and DNS count. Evidence for whether
     * the USB gadget became a Network at all, and whether its lease was
     * accepted.
     */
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

    private static boolean hasLimelightSubnet(LinkProperties linkProperties) {
        // Only the two Limelight /28s qualify. Keep this in sync with
        // the watchdog's MAC table and each Pi's udhcpd.conf.
        for (LinkAddress linkAddress : linkProperties.getLinkAddresses()) {
            if (!(linkAddress.getAddress() instanceof Inet4Address)) continue;
            byte[] octets = linkAddress.getAddress().getAddress();
            if ((octets[0] & 0xff) == Settings.LIMELIGHT.NETWORK.FIRST_OCTET
                    && (octets[1] & 0xff) == Settings.LIMELIGHT.NETWORK.SECOND_OCTET
                    && ((octets[2] & 0xff) == Settings.LIMELIGHT.NETWORK.LL1_THIRD_OCTET
                            || (octets[2] & 0xff) == Settings.LIMELIGHT.NETWORK.LL2_THIRD_OCTET)) {
                return true;
            }
        }
        return false;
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
    // IO helpers
    //----------------------------------------------------------------------------------------------

    public static byte[] readAll(InputStream stream) throws IOException {
        try (InputStream input = new BufferedInputStream(stream)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream(Settings.LIMELIGHT.BUFFER.READ_ALL_INITIAL_CAPACITY_BYTES);
            byte[] buffer = new byte[Settings.LIMELIGHT.BUFFER.READ_CHUNK_BYTES];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    public static String readAllOrEmpty(InputStream stream) {
        if (stream == null) return "";
        try {
            return new String(readAll(stream), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * Builds the JSON body {@code reporter.py} accepts on {@code POST
     * /report}: {@code whiteness_percent} in [0, 100], {@code scaled}
     * (= whiteness x 4) in [0, 400], and a per-target {@code sequence}
     * counter. The reporter rejects out-of-range values, so keep the
     * x4 rule here — both places — rather than duplicating it.
     */
    public static String formatJsonReport(double percent, double scaled, int sequence) {
        String format = "{\"" + Settings.LIMELIGHT.JSON.WHITENESS_PERCENT + "\":%.3f,\""
                + Settings.LIMELIGHT.JSON.SCALED + "\":%.3f,\""
                + Settings.LIMELIGHT.JSON.SEQUENCE + "\":%d}";
        return String.format(Locale.US, format, percent, scaled, sequence);
    }
}
