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

/**
 * HTTP client for a Limelight (Raspberry Pi) over the USB Ethernet link,
 * as a reusable utility for any OpMode that talks to a Limelight.
 *
 * The hub is the USB host; each Limelight gadget gets its own /28:
 * Limelight 1 ({@link #LIMELIGHT_1_HOST}, hub address 10.12.194.2/28) and
 * Limelight 2 ({@link #LIMELIGHT_2_HOST}, hub address 10.12.195.2/28).
 * The hub-side {@code /system/bin/usb-bringup.sh} watchdog (launched by
 * init via {@code /system/etc/init/usb-bringup.rc}) brings each usb*
 * interface up with its static address and a {@code local_network} route
 * automatically, keyed by the gadget's host MAC.
 *
 * On this hub build Android's EthernetService never registers usb0/usb1
 * as Networks, so {@link #openConnection(URL)} prefers
 * {@link Network#openConnection(URL)} when Android has registered a
 * Network owning a 10.12.194.x or 10.12.195.x address, and falls back to
 * a plain {@link URL#openConnection()}. The fallback still reaches the
 * Limelight because the kernel routes it via the only interface owning
 * its /28 — provided the route also exists in the {@code local_network}
 * table that app sockets are marked into (the watchdog adds it).
 * The Driver Station Wi-Fi link is untouched either way.
 */
public final class LimelightConnection {
    public static final String LIMELIGHT_1_HOST = "10.12.194.1";
    public static final String LIMELIGHT_2_HOST = "10.12.195.1";
    /** Back-compat aliases for Limelight 1. */
    public static final String LIMELIGHT_HOST = LIMELIGHT_1_HOST;
    public static final String CAMERA_BASE = "http://" + LIMELIGHT_HOST + ":8080";
    public static final String REPORTER_BASE = "http://" + LIMELIGHT_HOST + ":8090";

    public static final int CONNECT_TIMEOUT_MS = 1500;
    public static final int READ_TIMEOUT_MS = 3000;

    private final ConnectivityManager connectivityManager;
    private final String host;

    private Network limelightNetwork;
    private String networkLabel = "none";
    private String networkDump = "(not sampled)";

    /** Targets Limelight 1 ({@link #LIMELIGHT_1_HOST}). */
    public LimelightConnection(Context context) {
        this(context, LIMELIGHT_1_HOST);
    }

    /** Targets the Limelight at {@code host} (e.g. {@link #LIMELIGHT_2_HOST}). */
    public LimelightConnection(Context context, String host) {
        this.host = host;
        connectivityManager = (ConnectivityManager) context
                .getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    /** This instance's target Limelight host. */
    public String host() {
        return host;
    }

    /** {@code http://<host>:8080} — camstream snapshot endpoint. */
    public String cameraBase() {
        return "http://" + host + ":8080";
    }

    /** {@code http://<host>:8090} — reporter endpoint. */
    public String reporterBase() {
        return "http://" + host + ":8090";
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
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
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
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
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
            readAllOrEmpty(connection.getInputStream());
        } finally {
            connection.disconnect();
        }
    }

    /** POSTs a JSON body to {@code url}, requiring a 2xx response, and returns the response body. */
    public String postJsonForBody(URL url, String body) throws IOException {
        HttpURLConnection connection = openConnection(url);
        try {
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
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
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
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
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 OutputStream output = new BufferedOutputStream(new FileOutputStream(destination))) {
                byte[] buffer = new byte[64 * 1024];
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
        for (LinkAddress linkAddress : linkProperties.getLinkAddresses()) {
            if (!(linkAddress.getAddress() instanceof Inet4Address)) continue;
            byte[] octets = linkAddress.getAddress().getAddress();
            if ((octets[0] & 0xff) == 10
                    && (octets[1] & 0xff) == 12
                    && ((octets[2] & 0xff) == 194 || (octets[2] & 0xff) == 195)) {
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
            ByteArrayOutputStream output = new ByteArrayOutputStream(256 * 1024);
            byte[] buffer = new byte[16 * 1024];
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

    public static String formatJsonReport(double percent, double scaled, int sequence) {
        return String.format(Locale.US,
                "{\"whiteness_percent\":%.3f,\"scaled\":%.3f,\"sequence\":%d}",
                percent, scaled, sequence);
    }
}
