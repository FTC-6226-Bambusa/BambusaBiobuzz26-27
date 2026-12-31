package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import android.os.SystemClock;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import java.util.Locale;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LLConnection;

/**
 * Reads the white-pixel percentage from Limelight 1 only
 * ({@code 10.12.194.1} / the {@code 194} subnet) using the Pi-side
 * brightness pipeline (id 0, {@code "brightness"}) on the single
 * {@code :8080} server. Each {@code POST /pipeline/update} with no
 * input returns {@code doubles = [whiteness_percent, scaled]}; the
 * Pi itself logs the measurement to {@code light-percentage.jsonl}
 * when its pipeline is configured with {@code log_to_file: true}.
 *
 * The hub is the USB host; the Limelight gadget is 10.12.194.1. A DHCP
 * lease for the hub (10.12.194.2/28) must already exist. Requests go
 * through {@link LLConnection}, which binds to the USB Ethernet
 * Network when Android has registered one and otherwise falls back
 * to the kernel {@code local_network} route, so the Driver Station
 * Wi-Fi link is untouched.
 */
@TeleOp(name = "Light Percentage Reporter", group = "Test")
public class LightPercentageReporter extends LinearOpMode {
    // All hosts, ports, timeouts and intervals live in
    // Settings.LIMELIGHT (Config/LimelightSettings.java). The single
    // :8080 base URL is built from the LL1 host + CAMERA_PORT on
    // demand (see llBase()).

    private volatile boolean running = false;
    private volatile String status = "Idle";
    private volatile double whitenessPercent = 0.0;
    private volatile double scaled = 0.0;
    private volatile int reportCount = 0;
    private volatile String lastError = "";
    private volatile String networkLabel = "none";
    private volatile String networkDump = "(not sampled)";
    private long lastDumpMs = 0L;

    private LLConnection conn;
    private Thread worker;

    /** {@code http://<LL1 host>:<camera port>} — the Pi's single HTTP server. */
    private static String llBase() {
        return "http://" + Settings.LIMELIGHT.NETWORK.LL1_HOST + ":"
                + Settings.LIMELIGHT.NETWORK.CAMERA_PORT;
    }

    @Override
    public void runOpMode() {
        conn = new LLConnection(hardwareMap.appContext, Settings.LIMELIGHT.NETWORK.LL1_HOST);

        telemetry.addData("LL1", llBase());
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
                sleep(Settings.LIMELIGHT.POLLING.TELEMETRY_INTERVAL_MS);
            }
        } finally {
            running = false;
            Thread thread = worker;
            worker = null;
            if (thread != null) {
                thread.interrupt();
                try {
                    thread.join(Settings.LIMELIGHT.THREADS.JOIN_TIMEOUT_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private void workerLoop() {
        while (running) {
            long cycleStartMs = SystemClock.elapsedRealtime();
            try {
                if (SystemClock.elapsedRealtime() - lastDumpMs
                        >= Settings.LIMELIGHT.POLLING.DIAGNOSTICS_INTERVAL_MS) {
                    conn.refreshDiagnostics();
                    networkLabel = conn.networkLabel();
                    networkDump = conn.networkDump();
                    lastDumpMs = SystemClock.elapsedRealtime();
                }
                if (conn.getPipelineId() != Settings.LIMELIGHT.PIPELINE.BRIGHTNESS_ID
                        && !conn.setPipeline(Settings.LIMELIGHT.PIPELINE.BRIGHTNESS_ID)) {
                    status = "Error";
                    lastError = conn.getLastError();
                    conn.invalidate();
                    sleepUntil(cycleStartMs);
                    continue;
                }
                if (!conn.update()) {
                    status = "Error";
                    lastError = conn.getLastError();
                    conn.invalidate();
                    sleepUntil(cycleStartMs);
                    continue;
                }
                double[] doubles = conn.getDoubles();
                if (doubles == null || doubles.length < 2) {
                    status = "Error";
                    lastError = "brightness update returned no doubles";
                    conn.invalidate();
                    sleepUntil(cycleStartMs);
                    continue;
                }
                whitenessPercent = doubles[0];
                scaled = doubles[1];
                reportCount++;
                status = "OK";
                lastError = "";
            } catch (RuntimeException e) {
                status = "Error";
                lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                conn.invalidate();
            }

            sleepUntil(cycleStartMs);
        }
    }

    private static void sleepUntil(long cycleStartMs) {
        long remaining = Settings.LIMELIGHT.POLLING.PERCENTAGE_CYCLE_INTERVAL_MS
                - (SystemClock.elapsedRealtime() - cycleStartMs);
        SystemClock.sleep(Math.max(remaining, Settings.LIMELIGHT.POLLING.MIN_CYCLE_SLEEP_MS));
    }
}
