package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LimelightConnection;

import java.io.IOException;
import java.net.URL;
import java.util.Locale;

/**
 * Combined Limelight percentage test: polls <b>both</b> Limelights in
 * one OpMode and measures the white-pixel percentage of each snapshot.
 *
 * Limelight 1 ({@link LimelightConnection#LIMELIGHT_1_HOST}) is the
 * authoritative brightness source — its whiteness/scaled values are
 * the "reported brightness". Limelight 2
 * ({@link LimelightConnection#LIMELIGHT_2_HOST}) is a secondary reading.
 * Each Limelight's measurement is POSTed to that Limelight's own
 * reporter (which appends it to that Pi's light-percentage.jsonl), so
 * the per-Pi storage design is unchanged.
 *
 * Errors are isolated per target: one Limelight failing does not stop
 * the other from being polled and reported.
 */
@TeleOp(name = "Limelight Combined Percentage Test", group = "Test")
public class LimelightCombinedPercentageTest extends LinearOpMode {
    private static final long CYCLE_MS = 200L;           // fetch/measure each target at 5 Hz
    private static final long REPORT_INTERVAL_MS = 500L; // post at 2 Hz per target

    private static final int DECODE_SAMPLE_SIZE = 2;     // 640x360 from 1280x720
    private static final int SAMPLE_STEP = 1;            // use every decoded pixel
    private static final int WHITE_MIN_BRIGHTNESS = 200;
    private static final int WHITE_MAX_CHANNEL_SPREAD = 30;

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
                new Target("LL1", LimelightConnection.LIMELIGHT_1_HOST,
                        new LimelightConnection(hardwareMap.appContext, LimelightConnection.LIMELIGHT_1_HOST)),
                new Target("LL2", LimelightConnection.LIMELIGHT_2_HOST,
                        new LimelightConnection(hardwareMap.appContext, LimelightConnection.LIMELIGHT_2_HOST)),
        };

        for (Target target : targets) {
            telemetry.addData(target.label + " Camera", target.usb.cameraBase() + "/snapshot");
            telemetry.addData(target.label + " Reporter", target.usb.reporterBase() + "/report");
        }
        telemetry.addLine("LL1 is the reported brightness; LL2 is secondary.");
        telemetry.update();

        waitForStart();
        if (isStopRequested()) return;

        running = true;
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
            status = anyOk ? "OK" : (anyMeasured ? "Partial" : "Error");
            sleepUntil(cycleStartMs);
        }
    }

    /** Fetches, measures and (throttled) reports one target. Returns true on a fresh measurement. */
    private boolean poll(Target target) {
        try {
            if (SystemClock.elapsedRealtime() - target.lastDiagnosticsMs >= 1000L) {
                target.usb.refreshDiagnostics();
                target.lastDiagnosticsMs = SystemClock.elapsedRealtime();
            }

            byte[] jpeg = target.usb.getBytes(new URL(target.usb.cameraBase() + "/snapshot"));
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
            target.scaled = percent * 4.0;
            target.measured = true;
            target.lastError = "";

            long now = SystemClock.elapsedRealtime();
            if (now - target.lastReportMs >= REPORT_INTERVAL_MS) {
                target.usb.postJson(new URL(target.usb.reporterBase() + "/report"),
                        LimelightConnection.formatJsonReport(percent, percent * 4.0, target.sequence));
                target.lastReportMs = now;
                target.sequence++;
                target.reportCount++;
            }
            return true;
        } catch (IOException | RuntimeException e) {
            target.lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            target.usb.invalidate(); // re-resolve the Network after replug or DHCP change
            return false;
        }
    }

    private double measureWhiteness(Target target, Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int needed = width * height;
        if (target.pixelBuffer == null || target.pixelBuffer.length < needed) {
            target.pixelBuffer = new int[needed];
        }
        bitmap.getPixels(target.pixelBuffer, 0, width, 0, 0, width, height);
        return Whiteness.percentage(
                target.pixelBuffer, width, height, SAMPLE_STEP,
                WHITE_MIN_BRIGHTNESS, WHITE_MAX_CHANNEL_SPREAD);
    }

    private static Bitmap decode(byte[] jpeg) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = DECODE_SAMPLE_SIZE;
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, options);
    }

    private static void sleepUntil(long cycleStartMs) {
        long remaining = CYCLE_MS - (SystemClock.elapsedRealtime() - cycleStartMs);
        SystemClock.sleep(Math.max(remaining, 5L));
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
