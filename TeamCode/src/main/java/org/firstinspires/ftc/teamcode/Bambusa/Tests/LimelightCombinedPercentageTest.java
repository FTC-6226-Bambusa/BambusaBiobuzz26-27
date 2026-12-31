package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import android.os.SystemClock;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import java.util.Locale;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LLConnection;

/**
 * Combined Limelight percentage test: polls <b>both</b> Limelights in
 * one OpMode and reads the white-pixel percentage of each from the
 * Pi-side brightness pipeline (id 0, {@code "brightness"}) on the
 * single {@code :8080} server.
 *
 * Limelight 1 ({@code Settings.LIMELIGHT.NETWORK.LL1_HOST}) is the
 * authoritative brightness source — its whiteness/scaled values are
 * the "reported brightness". Limelight 2
 * ({@code Settings.LIMELIGHT.NETWORK.LL2_HOST}) is a secondary reading.
 * Each Pi logs its own measurement to {@code light-percentage.jsonl}
 * when its pipeline is configured with {@code log_to_file: true}.
 *
 * Errors are isolated per target: one Limelight failing does not stop
 * the other from being polled.
 *
 * <p><b>How one cycle works</b> (per Limelight, on a background worker
 * thread so the OpMode loop never waits on HTTP): ensure the
 * brightness pipeline is selected, call {@code update()} with no
 * input, and read {@code doubles[0]} ({@code whiteness_percent}) and
 * {@code doubles[1]} ({@code scaled}) directly.
 *
 * <p><b>Why a worker thread.</b> A single request can take up to the
 * 3 s read timeout. Doing that inside {@code runOpMode()}'s loop would
 * stall telemetry and look frozen on the Driver Station; the worker
 * does the I/O and only publishes results (volatile fields) for the
 * loop to display.
 */
@TeleOp(name = "Limelight Combined Percentage Test", group = "Test")
public class LimelightCombinedPercentageTest extends LinearOpMode {
    // All cycle rates live in Settings.LIMELIGHT
    // (Config/LimelightSettings.java). The Pi-side brightness
    // pipeline computes whiteness with threshold 200 and scale 4.0.

    /** Per-Limelight state. */
    private static final class Target {
        final String label;
        final String host;
        final LLConnection ll;
        volatile double whitenessPercent = 0.0;
        volatile double scaled = 0.0;
        volatile int reportCount = 0;
        volatile String lastError = "";
        volatile boolean measured = false;
        long lastDiagnosticsMs = 0L;

        Target(String label, String host, LLConnection ll) {
            this.label = label;
            this.host = host;
            this.ll = ll;
        }
    }

    private volatile boolean running = false;
    private volatile String status = "Idle";
    private Target[] targets;
    private Thread worker;

    @Override
    public void runOpMode() {
        targets = new Target[] {
                new Target(Settings.LIMELIGHT.NETWORK.LL1_LABEL, Settings.LIMELIGHT.NETWORK.LL1_HOST,
                        new LLConnection(hardwareMap.appContext, Settings.LIMELIGHT.NETWORK.LL1_HOST)),
                new Target(Settings.LIMELIGHT.NETWORK.LL2_LABEL, Settings.LIMELIGHT.NETWORK.LL2_HOST,
                        new LLConnection(hardwareMap.appContext, Settings.LIMELIGHT.NETWORK.LL2_HOST)),
        };

        for (Target target : targets) {
            telemetry.addData(target.label + " LL", "http://" + target.host + ":"
                    + Settings.LIMELIGHT.NETWORK.CAMERA_PORT);
        }
        telemetry.addLine("LL1 is the reported brightness; LL2 is secondary.");
        telemetry.update();

        waitForStart();
        if (isStopRequested()) return;

        running = true;
        // All HTTP happens on this thread; the loop below only prints
        // telemetry from volatile fields, so it stays responsive.
        worker = new Thread(this::workerLoop, "limelight-combined-percentage-test");
        worker.start();

        try {
            while (opModeIsActive()) {
                telemetry.addData("Status", status);
                telemetry.addData("Reported brightness (LL1 scaled x4)",
                        String.format(Locale.US, "%.2f", targets[0].scaled));
                for (Target target : targets) {
                    telemetry.addData(target.label + " Whiteness %",
                            String.format(Locale.US, "%.2f", target.whitenessPercent));
                    telemetry.addData(target.label + " Scaled x4",
                            String.format(Locale.US, "%.2f", target.scaled));
                    telemetry.addData(target.label + " Reports", target.reportCount);
                    telemetry.addData(target.label + " Last error", target.lastError);
                }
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
            boolean anyOk = false;
            boolean anyMeasured = false;
            for (Target target : targets) {
                if (poll(target)) {
                    anyOk = true;
                }
                if (target.measured) {
                    anyMeasured = true;
                }
            }
            // OK: at least one fresh measurement this cycle. Partial:
            // nothing new, but a target measured earlier (stale data —
            // the link may be flapping). Error: never measured.
            status = anyOk ? "OK" : (anyMeasured ? "Partial" : "Error");
            sleepUntil(cycleStartMs);
        }
    }

    /** Reads one target's brightness. Returns true on a fresh measurement. */
    private boolean poll(Target target) {
        try {
            // Refresh network diagnostics once a second; the dump is
            // only for the Driver Station display.
            if (SystemClock.elapsedRealtime() - target.lastDiagnosticsMs
                    >= Settings.LIMELIGHT.POLLING.DIAGNOSTICS_INTERVAL_MS) {
                target.ll.refreshDiagnostics();
                target.lastDiagnosticsMs = SystemClock.elapsedRealtime();
            }

            if (target.ll.getPipelineId() != Settings.LIMELIGHT.PIPELINE.BRIGHTNESS_ID
                    && !target.ll.setPipeline(Settings.LIMELIGHT.PIPELINE.BRIGHTNESS_ID)) {
                target.lastError = target.ll.getLastError();
                target.ll.invalidate();
                return false;
            }

            if (!target.ll.update()) {
                target.lastError = target.ll.getLastError();
                // The Network may have vanished (replug); drop the cache
                // so the next cycle re-resolves it.
                target.ll.invalidate();
                return false;
            }

            double[] doubles = target.ll.getDoubles();
            if (doubles == null || doubles.length < 2) {
                target.lastError = "brightness update returned no doubles";
                target.ll.invalidate();
                return false;
            }

            target.whitenessPercent = doubles[0];
            target.scaled = doubles[1];
            target.measured = true;
            target.lastError = "";
            target.reportCount++;
            return true;
        } catch (RuntimeException e) {
            target.lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            // The Network may have vanished (replug); drop the cache so
            // the next cycle re-resolves it.
            target.ll.invalidate();
            return false;
        }
    }

    private static void sleepUntil(long cycleStartMs) {
        long remaining = Settings.LIMELIGHT.POLLING.PERCENTAGE_CYCLE_INTERVAL_MS
                - (SystemClock.elapsedRealtime() - cycleStartMs);
        SystemClock.sleep(Math.max(remaining, Settings.LIMELIGHT.POLLING.MIN_CYCLE_SLEEP_MS));
    }
}
