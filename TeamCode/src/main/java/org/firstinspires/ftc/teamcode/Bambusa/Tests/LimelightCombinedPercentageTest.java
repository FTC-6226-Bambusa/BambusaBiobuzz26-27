package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LimelightConnection;

import java.io.IOException;
import java.net.URL;
import java.util.Locale;

/**
 * Combined Limelight percentage test: polls <b>both</b> Limelights in
 * one OpMode and measures the white-pixel percentage of each snapshot.
 *
 * Limelight 1 ({@code Settings.LIMELIGHT.NETWORK.LL1_HOST}) is the
 * authoritative brightness source — its whiteness/scaled values are
 * the "reported brightness". Limelight 2
 * ({@code Settings.LIMELIGHT.NETWORK.LL2_HOST}) is a secondary reading.
 * Each Limelight's measurement is POSTed to that Limelight's own
 * reporter (which appends it to that Pi's light-percentage.jsonl), so
 * the per-Pi storage design is unchanged.
 *
 * Errors are isolated per target: one Limelight failing does not stop
 * the other from being polled and reported.
 *
 * <p><b>How one cycle works</b> (per Limelight, on a background worker
 * thread so the OpMode loop never waits on HTTP): fetch {@code
 * /snapshot} → decode the JPEG (downsampled) → count white pixels →
 * POST the measurement to that Pi's reporter, throttled to 2 Hz.
 *
 * <p><b>Why a worker thread.</b> A single request can take up to the
 * 3 s read timeout. Doing that inside {@code runOpMode()}'s loop would
 * stall telemetry and look frozen on the Driver Station; the worker
 * does the I/O and only publishes results (volatile fields) for the
 * loop to display.
 *
 * <p><b>Redesign notes.</b> The white-pixel thresholds
 * ({@code Settings.LIMELIGHT.BRIGHTNESS}) define what counts as
 * "white light" — tune them if a different light source is used.
 * The {@code SCALED_MULTIPLIER} scaled value is a legacy convention
 * from the original reporter; the Pi validates it in [0, 400], so
 * keep the multiplier in sync with {@code reporter.py}.
 */
@TeleOp(name = "Limelight Combined Percentage Test", group = "Test")
public class LimelightCombinedPercentageTest extends LinearOpMode {
    // All cycle rates and brightness thresholds live in
    // Settings.LIMELIGHT (Config/LimelightSettings.java).

    /** Per-Limelight state. */
    private static final class Target {
        final String label;
        final String usbHost;
        final LimelightConnection usb;
        volatile double whitenessPercent = 0.0;
        volatile double scaled = 0.0;
        volatile int reportCount = 0;
        volatile String lastError = "";
        volatile boolean measured = false;
        int sequence = 0;
        long lastReportMs = 0L;
        long lastDiagnosticsMs = 0L;
        int[] pixelBuffer;

        Target(String label, String host, LimelightConnection usb) {
            this.label = label;
            this.usbHost = host;
            this.usb = usb;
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
                        new LimelightConnection(hardwareMap.appContext, Settings.LIMELIGHT.NETWORK.LL1_HOST)),
                new Target(Settings.LIMELIGHT.NETWORK.LL2_LABEL, Settings.LIMELIGHT.NETWORK.LL2_HOST,
                        new LimelightConnection(hardwareMap.appContext, Settings.LIMELIGHT.NETWORK.LL2_HOST)),
        };

        for (Target target : targets) {
            telemetry.addData(target.label + " Camera", target.usb.cameraBase() + Settings.LIMELIGHT.ENDPOINTS.SNAPSHOT);
            telemetry.addData(target.label + " Reporter", target.usb.reporterBase() + Settings.LIMELIGHT.ENDPOINTS.REPORT);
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

    /** Fetches, measures and (throttled) reports one target. Returns true on a fresh measurement. */
    private boolean poll(Target target) {
        try {
            // Refresh network diagnostics once a second; the dump is
            // only for the Driver Station display.
            if (SystemClock.elapsedRealtime() - target.lastDiagnosticsMs >= Settings.LIMELIGHT.POLLING.DIAGNOSTICS_INTERVAL_MS) {
                target.usb.refreshDiagnostics();
                target.lastDiagnosticsMs = SystemClock.elapsedRealtime();
            }

            byte[] jpeg = target.usb.getBytes(new URL(target.usb.cameraBase() + Settings.LIMELIGHT.ENDPOINTS.SNAPSHOT));
            Bitmap bitmap = decode(jpeg);
            if (bitmap == null) {
                throw new IOException("JPEG decode failed");
            }

            double percent;
            try {
                percent = measureWhiteness(target, bitmap);
            } finally {
                bitmap.recycle();
            }

            target.whitenessPercent = percent;
            target.scaled = percent * Settings.LIMELIGHT.BRIGHTNESS.SCALED_MULTIPLIER;
            target.measured = true;
            target.lastError = "";

            // Report less often than we fetch: the JSONL is a data
            // log, not a live feed.
            long now = SystemClock.elapsedRealtime();
            if (now - target.lastReportMs >= Settings.LIMELIGHT.POLLING.REPORT_INTERVAL_MS) {
                target.usb.postJson(new URL(target.usb.reporterBase() + Settings.LIMELIGHT.ENDPOINTS.REPORT),
                        LimelightConnection.formatJsonReport(percent,
                                percent * Settings.LIMELIGHT.BRIGHTNESS.SCALED_MULTIPLIER, target.sequence));
                target.lastReportMs = now;
                target.sequence++;
                target.reportCount++;
            }
            return true;
        } catch (IOException | RuntimeException e) {
            target.lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            // The Network may have vanished (replug); drop the cache so
            // the next cycle re-resolves it.
            target.usb.invalidate();
            return false;
        }
    }

    private double measureWhiteness(Target target, Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int needed = width * height;
        // Reuse one pixel buffer per target instead of allocating a
        // fresh array for every frame (avoids GC churn at 5 Hz).
        if (target.pixelBuffer == null || target.pixelBuffer.length < needed) {
            target.pixelBuffer = new int[needed];
        }
        bitmap.getPixels(target.pixelBuffer, 0, width, 0, 0, width, height);
        return Whiteness.percentage(
                target.pixelBuffer, width, height, Settings.LIMELIGHT.BRIGHTNESS.SAMPLE_STEP,
                Settings.LIMELIGHT.BRIGHTNESS.WHITE_MIN_BRIGHTNESS,
                Settings.LIMELIGHT.BRIGHTNESS.WHITE_MAX_CHANNEL_SPREAD);
    }

    private static Bitmap decode(byte[] jpeg) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = Settings.LIMELIGHT.BRIGHTNESS.DECODE_SAMPLE_SIZE;
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, options);
    }

    private static void sleepUntil(long cycleStartMs) {
        long remaining = Settings.LIMELIGHT.POLLING.PERCENTAGE_CYCLE_INTERVAL_MS
                - (SystemClock.elapsedRealtime() - cycleStartMs);
        SystemClock.sleep(Math.max(remaining, Settings.LIMELIGHT.POLLING.MIN_CYCLE_SLEEP_MS));
    }

    /**
     * Pure white-pixel percentage calculation. Static and Android-free so it
     * can be exercised independently of the OpMode lifecycle.
     *
     * A pixel is "white" when it is <b>bright</b> and <b>neutral</b>:
     *   max(R,G,B) >= minBrightness                  (bright — rules out dim gray)
     *   AND max(R,G,B) - min(R,G,B) <= maxChannelSpread
     *                                                (neutral — rules out bright red/blue)
     * So a bright red pixel fails the second test and a dim gray pixel
     * fails the first; only near-white light counts.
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
