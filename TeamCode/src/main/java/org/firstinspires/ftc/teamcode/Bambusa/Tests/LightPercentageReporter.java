package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.os.SystemClock;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Pulls a JPEG from the Limelight's camstream, measures the white-pixel
 * percentage, multiplies by 4, and POSTs the result to reporter.py on the
 * Limelight (which appends it to light-percentage.jsonl).
 *
 * The hub is the USB host; the Limelight gadget is 10.12.194.1. A DHCP lease
 * for the hub (10.12.194.2/28) must already exist. All requests are bound to
 * the USB Ethernet Network explicitly, so the Driver Station Wi-Fi link is
 * untouched.
 */
@TeleOp(name = "Light Percentage Reporter", group = "Test")
public class LightPercentageReporter extends LinearOpMode {
    private static final String LIMELIGHT_HOST = "10.12.194.1";
    private static final String CAMERA_BASE = "http://" + LIMELIGHT_HOST + ":8080";
    private static final String REPORTER_BASE = "http://" + LIMELIGHT_HOST + ":8090";

    private static final int CONNECT_TIMEOUT_MS = 1500;
    private static final int READ_TIMEOUT_MS = 3000;
    private static final long CYCLE_MS = 200L;           // fetch/measure at 5 Hz
    private static final long REPORT_INTERVAL_MS = 500L; // post at 2 Hz

    private static final int DECODE_SAMPLE_SIZE = 2;     // 640x360 from 1280x720
    private static final int SAMPLE_STEP = 1;            // use every decoded pixel
    private static final int WHITE_MIN_BRIGHTNESS = 200;
    private static final int WHITE_MAX_CHANNEL_SPREAD = 30;

    private volatile boolean running = false;
    private volatile String status = "Idle";
    private volatile double whitenessPercent = 0.0;
    private volatile double scaled = 0.0;
    private volatile int reportCount = 0;
    private volatile String lastError = "";
    private volatile String networkLabel = "none";
    private volatile String networkDump = "(not sampled)";
    private long lastDumpMs = 0L;

    private ConnectivityManager connectivityManager;
    private Thread worker;
    private int[] pixelBuffer;

    @Override
    public void runOpMode() {
        connectivityManager = (ConnectivityManager) hardwareMap.appContext
                .getSystemService(Context.CONNECTIVITY_SERVICE);

        telemetry.addData("Camera", CAMERA_BASE + "/snapshot");
        telemetry.addData("Reporter", REPORTER_BASE + "/report");
        telemetry.addLine("Hub needs the 10.12.194.2 DHCP lease.");
        telemetry.update();

        waitForStart();
        if (isStopRequested()) return;

        running = true;
        worker = new Thread(this::workerLoop, "light-percentage-reporter");
        worker.start();

        try {
            while (opModeIsActive()) {
                telemetry.addData("Status", status);
                telemetry.addData("Network", networkLabel);
                telemetry.addData("Networks", networkDump);
                telemetry.addData("Whiteness %", String.format(Locale.US, "%.2f", whitenessPercent));
                telemetry.addData("Scaled x4", String.format(Locale.US, "%.2f", scaled));
                telemetry.addData("Reports", reportCount);
                telemetry.addData("Last error", lastError);
                telemetry.update();
                sleep(50);
            }
        } finally {
            running = false;
            Thread thread = worker;
            worker = null;
            if (thread != null) {
                thread.interrupt();
                try {
                    thread.join(1000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private void workerLoop() {
        Network network = null;
        long lastReportMs = 0L;
        int sequence = 0;

        while (running) {
            long cycleStartMs = SystemClock.elapsedRealtime();
            try {
                if (network == null) {
                    network = findLimelightNetwork();
                    if (network == null) {
                        long nowMs = SystemClock.elapsedRealtime();
                        if (nowMs - lastDumpMs >= 1000L) {
                            networkDump = describeNetworks();
                            lastDumpMs = nowMs;
                        }
                        status = "No 10.12.194.x network on the hub";
                        networkLabel = "none";
                        sleepUntil(cycleStartMs);
                        continue;
                    }
                    networkDump = describeNetworks();
                    lastDumpMs = SystemClock.elapsedRealtime();
                }
                networkLabel = network.toString();

                byte[] jpeg = fetchSnapshot(network);
                Bitmap bitmap = decode(jpeg);
                if (bitmap == null) {
                    throw new IOException("JPEG decode failed");
                }

                double percent;
                try {
                    percent = measureWhiteness(bitmap);
                } finally {
                    bitmap.recycle();
                }

                whitenessPercent = percent;
                scaled = percent * 4.0;
                status = "Measured";

                long now = SystemClock.elapsedRealtime();
                if (now - lastReportMs >= REPORT_INTERVAL_MS) {
                    postReport(network, percent, scaled, sequence);
                    lastReportMs = now;
                    sequence++;
                    reportCount++;
                }

                status = "OK";
                lastError = "";
            } catch (IOException | RuntimeException e) {
                status = "Error";
                lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                network = null; // re-resolve after replug or DHCP change
            }

            sleepUntil(cycleStartMs);
        }
    }

    private double measureWhiteness(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int needed = width * height;
        if (pixelBuffer == null || pixelBuffer.length < needed) {
            pixelBuffer = new int[needed];
        }
        bitmap.getPixels(pixelBuffer, 0, width, 0, 0, width, height);
        return Whiteness.percentage(
                pixelBuffer, width, height, SAMPLE_STEP,
                WHITE_MIN_BRIGHTNESS, WHITE_MAX_CHANNEL_SPREAD);
    }

    private static Bitmap decode(byte[] jpeg) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = DECODE_SAMPLE_SIZE;
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, options);
    }

    private static byte[] fetchSnapshot(Network network) throws IOException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(CAMERA_BASE + "/snapshot");
            connection = (HttpURLConnection) network.openConnection(url);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Connection", "close");

            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("snapshot HTTP " + code);
            }
            return readAll(connection.getInputStream());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static void postReport(Network network, double percent, double scaled, int sequence)
            throws IOException {
        String body = String.format(
                Locale.US,
                "{\"whiteness_percent\":%.3f,\"scaled\":%.3f,\"sequence\":%d}",
                percent, scaled, sequence);

        HttpURLConnection connection = null;
        try {
            URL url = new URL(REPORTER_BASE + "/report");
            connection = (HttpURLConnection) network.openConnection(url);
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
                throw new IOException("report HTTP " + code
                        + (detail.isEmpty() ? "" : ": " + detail));
            }
            readAllOrEmpty(connection.getInputStream());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * Only a Network that actually owns a 10.12.194.x address will do. There is
     * deliberately no transport-based fallback: sending requests over some other
     * Ethernet network would look like success while talking to the wrong box.
     */
    private Network findLimelightNetwork() {
        if (connectivityManager == null) return null;
        for (Network network : connectivityManager.getAllNetworks()) {
            LinkProperties linkProperties = connectivityManager.getLinkProperties(network);
            if (linkProperties != null && hasLimelightSubnet(linkProperties)) {
                return network;
            }
        }
        return null;
    }

    /**
     * One line per Network Android has registered: transport, interface, IPv4
     * addresses, default gateway and DNS count. This is the evidence for whether
     * the USB gadget became a Network at all, and whether its lease was accepted.
     */
    private String describeNetworks() {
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

    private static boolean hasLimelightSubnet(LinkProperties linkProperties) {
        for (LinkAddress linkAddress : linkProperties.getLinkAddresses()) {
            if (!(linkAddress.getAddress() instanceof Inet4Address)) continue;
            byte[] octets = linkAddress.getAddress().getAddress();
            if ((octets[0] & 0xff) == 10
                    && (octets[1] & 0xff) == 12
                    && (octets[2] & 0xff) == 194) {
                return true;
            }
        }
        return false;
    }

    private static void sleepUntil(long cycleStartMs) {
        long remaining = CYCLE_MS - (SystemClock.elapsedRealtime() - cycleStartMs);
        SystemClock.sleep(Math.max(remaining, 5L));
    }

    private static byte[] readAll(InputStream stream) throws IOException {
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

    private static String readAllOrEmpty(InputStream stream) {
        if (stream == null) return "";
        try {
            return new String(readAll(stream), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * Pure white-pixel percentage calculation. Static and Android-free so it
     * can be exercised independently of the OpMode lifecycle.
     *
     * A pixel is "white" when it is bright and nearly neutral:
     *   max(R,G,B) >= minBrightness
     *   AND max(R,G,B) - min(R,G,B) <= maxChannelSpread
     */
    static final class Whiteness {
        private Whiteness() {
        }

        static double percentage(
                int[] argb,
                int width,
                int height,
                int step,
                int minBrightness,
                int maxChannelSpread) {
            if (argb == null || width <= 0 || height <= 0) {
                return 0.0;
            }
            if (step < 1) {
                throw new IllegalArgumentException("step must be >= 1");
            }
            if (argb.length < width * height) {
                throw new IllegalArgumentException("pixel buffer is smaller than width * height");
            }

            int white = 0;
            int total = 0;

            for (int y = 0; y < height; y += step) {
                int row = y * width;
                for (int x = 0; x < width; x += step) {
                    int color = argb[row + x];
                    int red = (color >> 16) & 0xff;
                    int green = (color >> 8) & 0xff;
                    int blue = color & 0xff;

                    int brightest = Math.max(red, Math.max(green, blue));
                    int darkest = Math.min(red, Math.min(green, blue));

                    if (brightest >= minBrightness
                            && brightest - darkest <= maxChannelSpread) {
                        white++;
                    }
                    total++;
                }
            }

            return total == 0 ? 0.0 : white * 100.0 / total;
        }
    }
}