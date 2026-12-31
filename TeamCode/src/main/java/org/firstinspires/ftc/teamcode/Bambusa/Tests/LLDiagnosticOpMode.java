package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LLConnection;

/**
 * Diagnostic for the new C++ Limelight system ({@link LLConnection}),
 * written as a plain {@link OpMode}: {@link #init()} builds the
 * connections, {@link #init_loop()} lets the user pick a Pi and which
 * pipeline's results to watch before Start, {@link #start()}
 * automatically runs all pipeline tests, {@link #loop()} handles the
 * buttons and shows results, and {@link #stop()} cancels the worker.
 *
 * <p>Telemetry is split into two separate boxes so nothing is
 * confusing: a CONNECTION box (which Pi, whether it answers, which
 * pipeline is selected, what is currently running) and a PIPELINE
 * RESULTS box that shows only the results for one pipeline at a
 * time -- Brightness (pipeline 0) or Recorder (pipeline 1). Use
 * D-pad Up/Down to switch which pipeline's results are shown.
 *
 * <p>Controls (gamepad1 only -- A/B/X/Y and D-pad):
 *
 * <ul>
 *   <li>D-pad Up / Down: show Brightness or Recorder results</li>
 *   <li>D-pad Left / Right: switch between LL1 and LL2 (tests run
 *       again automatically for the new Pi)</li>
 *   <li>A: run all pipeline tests again</li>
 *   <li>B: ping the selected Pi (quick connectivity check)</li>
 *   <li>X: flash the Pi's LEDs (identify)</li>
 *   <li>Y: list the pipelines the Pi knows about</li>
 * </ul>
 *
 * <p>All network calls run on a daemon background thread;
 * {@link #loop()} only polls gamepad1 and updates Telemetry, and
 * {@link #stop()} cancels/interrupts the worker without joining it,
 * so Stop returns immediately. Recorder downloads go to
 * {@code getExternalFilesDir(Settings.LIMELIGHT.RECORDING.SAVE_DIR_NAME)}
 * as {@code ll-diagnostic-<LL1|LL2>.mjpg}.
 */
@TeleOp(name = "LL Diagnostic", group = "Test")
public class LLDiagnosticOpMode extends OpMode {
    /** Which pipeline's results the results box currently shows. */
    private enum DisplayPipeline {
        BRIGHTNESS, RECORDER
    }

    private enum RunKind {
        NONE, PING, IDENTIFY, LIST, FULL
    }

    private static final int BOX_INNER_WIDTH = 44;

    private LLConnection ll1;
    private LLConnection ll2;
    private LLConnection active;
    private String activeLabel = Settings.LIMELIGHT.NETWORK.LL1_LABEL;

    // Lifecycle / input state (main thread only).
    private volatile boolean started;
    private DisplayPipeline displayPipeline = DisplayPipeline.BRIGHTNESS;
    private boolean prevUp;
    private boolean prevDown;
    private boolean prevLeft;
    private boolean prevRight;
    private boolean prevA;
    private boolean prevB;
    private boolean prevX;
    private boolean prevY;

    // Written by the daemon worker thread, read by loop()'s
    // Telemetry update. Volatile so a stalled step is visible at once.
    private volatile String currentStep = "idle";
    private volatile String lastTestLabel = "No test run yet";
    private volatile boolean brightnessRan;
    private volatile boolean recorderRan;
    private volatile String pingResult = "not run";
    private volatile String identifyResult = "not run";
    private volatile String pipelinesResult = "not run";
    private volatile String setPipelineBrightnessResult = "not run";
    private volatile String brightnessUpdateResult = "not run";
    private volatile double brightnessWhiteness;
    private volatile double brightnessScaled;
    private volatile boolean brightnessHasValues;
    private volatile String notFoundResult = "not run";
    private volatile String nullStringUpdateResult = "not run";
    private volatile String nullDoublesUpdateResult = "not run";
    private volatile String doublesUpdateResult = "not run";
    private volatile String setEnabledResult = "not run";
    private volatile String recorderPipelineResult = "not run";
    private volatile String recorderStartResult = "not run";
    private volatile String recorderStatusResult = "not run";
    private volatile String recorderStopResult = "not run";
    private volatile String recorderListResult = "not run";
    private volatile String recorderDownloadResult = "not run";
    private volatile String recorderDeleteResult = "not run";
    private volatile String flushOnSwitchResult = "not run";

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile Thread worker;

    @Override
    public void init() {
        ll1 = new LLConnection(hardwareMap.appContext, Settings.LIMELIGHT.NETWORK.LL1_HOST);
        ll2 = new LLConnection(hardwareMap.appContext, Settings.LIMELIGHT.NETWORK.LL2_HOST);
        active = ll1;
        displayPipeline = DisplayPipeline.BRIGHTNESS;
        started = false;
        resetResults();
        showTelemetry();
    }

    /** Pre-Start: pick a Pi and choose which pipeline's results to
     *  watch, but run nothing yet. */
    @Override
    public void init_loop() {
        handleInputs(false);
        showTelemetry();
        pause();
    }

    @Override
    public void start() {
        started = true;
        cancelled.set(false);
        resetPrevStates();
        // Run every pipeline test automatically; no button press needed.
        startDiagnostics(RunKind.FULL);
    }

    @Override
    public void loop() {
        handleInputs(true);
        showTelemetry();
        pause();
    }

    @Override
    public void stop() {
        started = false;
        // Cancel and interrupt the daemon worker and return
        // immediately. Never join() here -- an in-flight socket call
        // is not interruptible and stop() must not block on it.
        cancelled.set(true);
        Thread w = worker;
        if (w != null) {
            w.interrupt();
        }
    }

    private void resetPrevStates() {
        prevUp = false;
        prevDown = false;
        prevLeft = false;
        prevRight = false;
        prevA = false;
        prevB = false;
        prevX = false;
        prevY = false;
    }

    /**
     * Shared button handling for {@code init_loop()} and {@code loop()}.
     * Viewing and Pi switching work whenever no test is running;
     * A / B / X / Y additionally require {@code allowRun} (i.e.
     * {@code loop()} after Start).
     */
    private void handleInputs(boolean allowRun) {
        boolean up = gamepad1.dpad_up;
        boolean down = gamepad1.dpad_down;
        boolean left = gamepad1.dpad_left;
        boolean right = gamepad1.dpad_right;
        boolean a = gamepad1.a;
        boolean b = gamepad1.b;
        boolean x = gamepad1.x;
        boolean y = gamepad1.y;

        if (!running.get()) {
            if (rising(up, prevUp) || rising(down, prevDown)) {
                // Only two pipelines: Up and Down both toggle the view.
                displayPipeline = (displayPipeline == DisplayPipeline.BRIGHTNESS)
                        ? DisplayPipeline.RECORDER : DisplayPipeline.BRIGHTNESS;
            }
            if (rising(left, prevLeft) || rising(right, prevRight)) {
                togglePi();
            }
            if (allowRun) {
                if (rising(a, prevA)) {
                    startDiagnostics(RunKind.FULL);
                }
                if (rising(b, prevB)) {
                    startDiagnostics(RunKind.PING);
                }
                if (rising(x, prevX)) {
                    startDiagnostics(RunKind.IDENTIFY);
                }
                if (rising(y, prevY)) {
                    startDiagnostics(RunKind.LIST);
                }
            }
        }

        prevUp = up;
        prevDown = down;
        prevLeft = left;
        prevRight = right;
        prevA = a;
        prevB = b;
        prevX = x;
        prevY = y;
    }

    private static boolean rising(boolean current, boolean previous) {
        return current && !previous;
    }

    private void togglePi() {
        if (active == ll1) {
            select(Settings.LIMELIGHT.NETWORK.LL2_LABEL, ll2);
        } else {
            select(Settings.LIMELIGHT.NETWORK.LL1_LABEL, ll1);
        }
        // Run all pipeline tests automatically for the newly
        // selected Pi (only once the OpMode has started).
        if (started && !running.get()) {
            startDiagnostics(RunKind.FULL);
        }
    }

    private void select(String label, LLConnection connection) {
        activeLabel = label;
        active = connection;
    }

    /**
     * Spawns the daemon worker that runs the requested test against
     * the Pi selected at this moment. No-op while a previous run is
     * still in flight.
     */
    private void startDiagnostics(RunKind kind) {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        resetResults();
        cancelled.set(false);
        currentStep = "starting";
        switch (kind) {
            case PING:
                lastTestLabel = "Ping";
                break;
            case IDENTIFY:
                lastTestLabel = "Identify (LED flash)";
                break;
            case LIST:
                lastTestLabel = "List pipelines";
                break;
            case FULL:
            default:
                lastTestLabel = "All pipeline tests";
                break;
        }
        brightnessRan = (kind == RunKind.FULL);
        recorderRan = (kind == RunKind.FULL);
        final LLConnection target = active;
        final String label = activeLabel;
        Thread t = new Thread(() -> {
            try {
                runDiagnostics(kind, target, label);
            } finally {
                currentStep = aborted() ? "cancelled" : "done";
                running.set(false);
            }
        }, "ll-diagnostic");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    private void resetResults() {
        pingResult = "not run";
        identifyResult = "not run";
        pipelinesResult = "not run";
        setPipelineBrightnessResult = "not run";
        brightnessUpdateResult = "not run";
        brightnessHasValues = false;
        notFoundResult = "not run";
        nullStringUpdateResult = "not run";
        nullDoublesUpdateResult = "not run";
        doublesUpdateResult = "not run";
        setEnabledResult = "not run";
        recorderPipelineResult = "not run";
        recorderStartResult = "not run";
        recorderStatusResult = "not run";
        recorderStopResult = "not run";
        recorderListResult = "not run";
        recorderDownloadResult = "not run";
        recorderDeleteResult = "not run";
        flushOnSwitchResult = "not run";
    }

    private boolean aborted() {
        return cancelled.get() || !started;
    }

    /** Sleeps in short slices, checking {@link #aborted()} between
     *  them, so a Stop during the autonomous-recording wait returns
     *  promptly instead of blocking for the whole wait. */
    private void waitQuietly(long totalMs) {
        long deadline = System.currentTimeMillis() + totalMs;
        while (!aborted()) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                return;
            }
            try {
                Thread.sleep(Math.min(50, remaining));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void pause() {
        try {
            Thread.sleep(Settings.LIMELIGHT.POLLING.TELEMETRY_INTERVAL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void showTelemetry() {
        showConnectionBox();
        telemetry.addLine();
        showPipelineResultsBox();
        telemetry.addLine();
        showControlsHelp();
        telemetry.update();
    }

    /** First square: connection state only, nothing else. */
    private void showConnectionBox() {
        String status;
        if (running.get()) {
            status = "Running: " + currentStep;
        } else if (!started) {
            status = "Waiting for Start";
        } else {
            status = "Idle (last test: " + lastTestLabel + ")";
        }
        showBox("CONNECTION", new String[] {
                "Pi: " + activeLabel + " (" + active.host() + ")",
                "Connected: " + active.isConnected(),
                "Pipeline: " + active.getPipelineId() + " / "
                        + String.valueOf(active.getPipelineName()),
                "Status: " + status,
                "Ping: " + pingResult,
                "Identify: " + identifyResult,
                "Pipelines: " + pipelinesResult,
                "Last error: " + (active.getLastError() == null
                        ? "None" : active.getLastError()),
        });
    }

    /** Second square: results for exactly one pipeline, chosen with
     *  D-pad Up/Down. */
    private void showPipelineResultsBox() {
        if (displayPipeline == DisplayPipeline.BRIGHTNESS) {
            showBox("BRIGHTNESS RESULTS (PIPELINE 0)", brightnessRows());
        } else {
            showBox("RECORDER RESULTS (PIPELINE 1)", recorderRows());
        }
    }

    private String[] brightnessRows() {
        if (!brightnessRan) {
            return new String[] {
                    "No brightness test has run yet.",
                    "Press A to run all pipeline tests."
            };
        }
        return new String[] {
                "Whiteness: " + (brightnessHasValues
                        ? String.format(Locale.US, "%.3f%%", brightnessWhiteness) : "-"),
                "Scaled (x4): " + (brightnessHasValues
                        ? String.format(Locale.US, "%.3f", brightnessScaled) : "-"),
                "Select pipeline: " + setPipelineBrightnessResult,
                "Update: " + brightnessUpdateResult,
                "Wrong-pipeline check (404): " + notFoundResult,
                "Null string input: " + nullStringUpdateResult,
                "Null doubles input: " + nullDoublesUpdateResult,
                "Doubles input: " + doublesUpdateResult,
                "Enable / disable: " + setEnabledResult,
        };
    }

    private String[] recorderRows() {
        if (!recorderRan) {
            return new String[] {
                    "No recorder test has run yet.",
                    "Press A to run all pipeline tests."
            };
        }
        return new String[] {
                "Select pipeline: " + recorderPipelineResult,
                "Start recording: " + recorderStartResult,
                "Status: " + recorderStatusResult,
                "Stop recording: " + recorderStopResult,
                "List files: " + recorderListResult,
                "Download file: " + recorderDownloadResult,
                "Delete file: " + recorderDeleteResult,
                "Flush on switch: " + flushOnSwitchResult,
                "doubles = [isRecording, elapsed, frames, size MB]",
        };
    }

    private void showControlsHelp() {
        telemetry.addLine("How to use:");
        telemetry.addLine("  D-pad Up/Down: show Brightness or Recorder results");
        telemetry.addLine("  D-pad Left/Right: switch between LL1 and LL2");
        telemetry.addLine("  A: run all pipeline tests again");
        telemetry.addLine("  B: ping the selected Pi");
        telemetry.addLine("  X: flash the Pi's LEDs (identify)");
        telemetry.addLine("  Y: list the Pi's pipelines");
        if (!started) {
            telemetry.addLine();
            telemetry.addLine("Select Pi with D-pad Left/Right:");
            telemetry.addLine("  LL1 = " + Settings.LIMELIGHT.NETWORK.LL1_HOST
                    + "   LL2 = " + Settings.LIMELIGHT.NETWORK.LL2_HOST);
            telemetry.addLine("Press Start on the Driver Station:");
            telemetry.addLine("all pipeline tests run automatically.");
        }
    }

    /** Draws one bordered square: a title row plus the given rows. */
    private void showBox(String title, String[] rows) {
        String border = "+" + repeat('-', BOX_INNER_WIDTH + 2) + "+";
        telemetry.addLine(border);
        telemetry.addLine("| " + pad(truncate(title, BOX_INNER_WIDTH), BOX_INNER_WIDTH) + " |");
        for (String row : rows) {
            telemetry.addLine("| " + pad(truncate(row, BOX_INNER_WIDTH), BOX_INNER_WIDTH) + " |");
        }
        telemetry.addLine(border);
    }

    /**
     * Blocking diagnostic suite. Runs only on the daemon worker
     * thread; checks {@link #aborted()} before every blocking call
     * and publishes {@link #currentStep} before each one so a stall
     * is visible on Telemetry immediately.
     */
    private void runDiagnostics(RunKind kind, LLConnection conn, String label) {
        switch (kind) {
            case PING:
                runPing(conn);
                break;
            case IDENTIFY:
                runIdentify(conn);
                break;
            case LIST:
                runListPipelines(conn);
                break;
            case FULL:
            default:
                runPing(conn);
                if (aborted()) return;
                runIdentify(conn);
                if (aborted()) return;
                runListPipelines(conn);
                if (aborted()) return;
                runBrightness(conn);
                if (aborted()) return;
                runRecorder(conn, label);
                break;
        }
    }

    private void runPing(LLConnection conn) {
        currentStep = "ping";
        if (aborted()) return;
        boolean pingOk = conn.ping();
        pingResult = pingOk
                ? "OK id=" + conn.getPipelineId() + " name=" + conn.getPipelineName()
                : "FAIL error=" + conn.getLastError();
    }

    private void runIdentify(LLConnection conn) {
        currentStep = "identify";
        if (aborted()) return;
        identifyResult = conn.identify() ? "OK" : "FAIL error=" + conn.getLastError();
    }

    private void runListPipelines(LLConnection conn) {
        currentStep = "listPipelines";
        if (aborted()) return;
        String[] pipelines = conn.listPipelines();
        pipelinesResult = pipelines.length == 0
                ? "FAIL/empty error=" + conn.getLastError()
                : String.join(", ", pipelines);
    }

    private void runBrightness(LLConnection conn) {
        currentStep = "setPipeline brightness";
        if (aborted()) return;
        setPipelineBrightnessResult = conn.setPipeline(Settings.LIMELIGHT.PIPELINE.BRIGHTNESS_ID)
                ? "OK id=" + conn.getPipelineId() + " name=" + conn.getPipelineName()
                : "FAIL error=" + conn.getLastError();

        currentStep = "brightness update";
        if (aborted()) return;
        boolean brightnessOk = conn.update();
        if (brightnessOk) {
            double[] doubles = conn.getDoubles();
            if (doubles != null && doubles.length >= 2) {
                brightnessWhiteness = doubles[0];
                brightnessScaled = doubles[1];
                brightnessHasValues = true;
            }
        }
        brightnessUpdateResult = brightnessOk
                ? "OK doubles=" + formatDoubles(conn.getDoubles())
                        + " text=" + String.valueOf(conn.getText())
                        + " image=" + (conn.getImage() == null ? "null"
                                : String.valueOf(conn.getImage().length))
                : "FAIL error=" + conn.getLastError();

        currentStep = "404 setPipeline";
        if (aborted()) return;
        int beforeId = conn.getPipelineId();
        String beforeName = conn.getPipelineName();
        boolean notFoundOk = conn.setPipeline("definitely-not-a-pipeline");
        boolean unchanged = conn.getPipelineId() == beforeId
                && (beforeName == null ? conn.getPipelineName() == null
                        : beforeName.equals(conn.getPipelineName()));
        notFoundResult = (!notFoundOk && unchanged)
                ? "OK (404 rejected, pipeline unchanged: " + beforeId + " / " + beforeName + ")"
                : "FAIL notFoundOk=" + notFoundOk + " unchanged=" + unchanged
                        + " now=" + conn.getPipelineId() + " / "
                        + String.valueOf(conn.getPipelineName())
                        + " error=" + conn.getLastError();

        currentStep = "update((String) null)";
        if (aborted()) return;
        boolean nullStringOk = conn.update((String) null);
        nullStringUpdateResult = nullStringOk
                ? "OK doubles=" + formatDoubles(conn.getDoubles())
                : "FAIL error=" + conn.getLastError();

        currentStep = "update((double[]) null)";
        if (aborted()) return;
        boolean nullDoublesOk = conn.update((double[]) null);
        nullDoublesUpdateResult = nullDoublesOk
                ? "OK doubles=" + formatDoubles(conn.getDoubles())
                : "FAIL error=" + conn.getLastError();

        currentStep = "update(double...)";
        if (aborted()) return;
        boolean doublesOk = conn.update(1.0, 2.0);
        doublesUpdateResult = doublesOk
                ? "OK doubles=" + formatDoubles(conn.getDoubles())
                        + " text=" + String.valueOf(conn.getText())
                : "FAIL error=" + conn.getLastError();

        currentStep = "setEnabled";
        if (aborted()) return;
        boolean disableOk = conn.setEnabled(false);
        if (aborted()) return;
        boolean enableOk = conn.setEnabled(true);
        setEnabledResult = "disable=" + (disableOk ? "OK" : "FAIL error=" + conn.getLastError())
                + " enable=" + (enableOk ? "OK" : "FAIL error=" + conn.getLastError());
    }

    private void runRecorder(LLConnection conn, String label) {
        currentStep = "setPipeline recorder";
        if (aborted()) return;
        boolean recorderSelected = conn.setPipeline(Settings.LIMELIGHT.PIPELINE.RECORDER_ID);
        recorderPipelineResult = recorderSelected
                ? "OK id=" + conn.getPipelineId() + " name=" + conn.getPipelineName()
                : "FAIL error=" + conn.getLastError();
        if (!recorderSelected) {
            recorderStartResult = "skipped";
            recorderStatusResult = "skipped";
            recorderStopResult = "skipped";
            recorderListResult = "skipped";
            recorderDownloadResult = "skipped";
            recorderDeleteResult = "skipped";
            flushOnSwitchResult = "skipped";
            return;
        }

        currentStep = "recorder start";
        if (aborted()) return;
        boolean startOk = conn.update("start");
        String startFile = conn.getText();
        recorderStartResult = startOk
                ? "OK file=" + String.valueOf(startFile)
                        + " doubles=" + formatDoubles(conn.getDoubles())
                : "FAIL error=" + conn.getLastError();
        if (!startOk) {
            recorderStatusResult = "skipped";
            recorderStopResult = "skipped";
            recorderListResult = "skipped";
            recorderDownloadResult = "skipped";
            recorderDeleteResult = "skipped";
            flushOnSwitchResult = "skipped";
            return;
        }

        // Autonomous-framerate proof: the Pi now records at ~15 fps
        // on its own between "start" and "stop", so wait ~1.2 s
        // sending ZERO updates (the old update()-gated recorder would
        // have produced ~1 frame here), then take at most one
        // "status" check and require >= 10 frames on "stop".
        currentStep = "recorder autonomous wait (1.2 s, no updates)";
        if (aborted()) return;
        waitQuietly(1200);
        if (aborted()) return;

        currentStep = "recorder status";
        boolean statusOk = conn.update("status");
        recorderStatusResult = statusOk
                ? "OK file=" + String.valueOf(conn.getText())
                        + " doubles=" + formatDoubles(conn.getDoubles())
                : "FAIL error=" + conn.getLastError();

        currentStep = "recorder stop";
        if (aborted()) return;
        boolean stopOk = conn.update("stop");
        String stopFile = conn.getText();
        String file = stopFile != null && !stopFile.isEmpty() ? stopFile : startFile;
        double[] stopDoubles = conn.getDoubles();
        double stopFrames = (stopDoubles != null && stopDoubles.length > 2)
                ? stopDoubles[2] : -1.0;
        boolean autonomousOk = stopOk && stopFrames >= 10.0;
        recorderStopResult = (autonomousOk ? "OK" : "FAIL")
                + " autonomous frames >= 10 (got "
                + String.format(Locale.US, "%.0f", stopFrames) + ")"
                + " file=" + String.valueOf(stopFile)
                + " doubles=" + formatDoubles(stopDoubles);

        currentStep = "recorder list";
        if (aborted()) return;
        boolean listOk = conn.update("list");
        recorderListResult = listOk
                ? "OK text=" + String.valueOf(conn.getText()).replace('\n', ',')
                : "FAIL error=" + conn.getLastError();

        currentStep = "recorder download";
        if (aborted()) return;
        if (file == null || file.isEmpty()) {
            recorderDownloadResult = "skipped: no filename from start/stop";
        } else {
            File saveDir = new File(
                    hardwareMap.appContext.getExternalFilesDir(
                            Settings.LIMELIGHT.RECORDING.SAVE_DIR_NAME), "");
            saveDir.mkdirs();
            File destination = new File(saveDir,
                    "ll-diagnostic-" + label + Settings.LIMELIGHT.RECORDING.FILE_NAME_SUFFIX);
            boolean downloadOk = conn.downloadFile(file, destination);
            recorderDownloadResult = downloadOk
                    ? "OK " + destination.getAbsolutePath() + " (" + destination.length() + " bytes)"
                    : "FAIL error=" + conn.getLastError();
        }

        currentStep = "recorder delete";
        if (aborted()) return;
        if (file == null || file.isEmpty()) {
            recorderDeleteResult = "skipped: no filename from start/stop";
        } else {
            boolean deleteOk = conn.update("delete:" + file);
            recorderDeleteResult = deleteOk
                    ? "OK deleted " + file
                    : "FAIL error=" + conn.getLastError();
        }

        // Flush-on-switch: start recording again, then switch away
        // without stopping. The Pi flushes/closes on deactivation.
        // Each step is a single bounded attempt (no retries): any
        // failure records FAIL and returns, so this can never hang.
        currentStep = "flush-on-switch";
        if (aborted()) return;
        boolean flushStartOk = conn.update("start");
        if (!flushStartOk) {
            flushOnSwitchResult = "FAIL start error=" + conn.getLastError();
            return;
        }
        if (aborted()) return;
        boolean switched = conn.setPipeline(Settings.LIMELIGHT.PIPELINE.BRIGHTNESS_ID);
        if (!switched) {
            flushOnSwitchResult = "FAIL switch to brightness error=" + conn.getLastError();
            return;
        }
        if (aborted()) return;
        if (!conn.setPipeline(Settings.LIMELIGHT.PIPELINE.RECORDER_ID)) {
            flushOnSwitchResult = "FAIL switch back to recorder error=" + conn.getLastError();
            return;
        }
        if (aborted()) return;
        boolean statusAfterOk = conn.update("status");
        double[] after = conn.getDoubles();
        boolean stopped = statusAfterOk && after != null && after.length > 0
                && after[0] == 0.0;
        flushOnSwitchResult = stopped
                ? "OK flushed (isRecording=0.0) doubles=" + formatDoubles(after)
                : "FAIL statusOk=" + statusAfterOk + " doubles="
                        + formatDoubles(after) + " error=" + conn.getLastError();
        // Leave the Pi on the brightness pipeline for the next run.
        if (!aborted()) {
            conn.setPipeline(Settings.LIMELIGHT.PIPELINE.BRIGHTNESS_ID);
        }
    }

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(c);
        }
        return sb.toString();
    }

    private static String pad(String value, int width) {
        StringBuilder sb = new StringBuilder(value);
        while (sb.length() < width) {
            sb.append(' ');
        }
        return sb.toString();
    }

    private static String truncate(String value, int width) {
        if (value.length() <= width || width < 4) {
            return value;
        }
        return value.substring(0, width - 3) + "...";
    }

    private static String formatDoubles(double[] values) {
        if (values == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(String.format(Locale.US, "%.3f", values[i]));
        }
        sb.append(']');
        return sb.toString();
    }
}
