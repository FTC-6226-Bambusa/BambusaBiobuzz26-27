package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import android.content.Context;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.function.BiConsumer;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

/**
 * Controls and downloads video recordings from both Limelights via
 * the C++ Limelight server's recorder pipeline (id 1) on the single
 * {@code :8080} HTTP server. This class only starts/stops recordings
 * and downloads the finished files over the USB Ethernet link;
 * recordings are MJPEG files (back-to-back JPEG frames) written on
 * the Pis. The Pis record autonomously at ~15 fps between
 * {@code "start"} and {@code "stop"}, so the Hub only starts/stops
 * and polls status for Telemetry.
 *
 * All network I/O that can block is done off the caller's thread:
 * status polling runs on a background thread, downloads run on
 * per-target daemon threads, and the bulk operations
 * ({@link #startRecordingAll()}, {@link #stopAndDownloadAll()},
 * {@link #clearAll()}) dispatch each Limelight onto its own
 * short-lived worker thread and join them, so a dead/unplugged Pi
 * (1.5 s connect timeout) never blocks the other Pi from starting,
 * stopping, or clearing immediately.
 *
 * <p><b>Pipeline guard.</b> {@link #ensureRecorderPipeline(Target)}
 * only calls {@code setPipeline(1)} when the Pi is not already on
 * pipeline 1: re-selecting the active pipeline triggers
 * {@code onDeactivate()} on the Pi and would stop a running
 * recording.
 *
 * <p><b>Redesign notes.</b> The hub-side file name is
 * {@code rec-<hub UTC timestamp>-<LL1|LL2>.mjpg}: the hub clock, not
 * the Pi's, because the Pis have no RTC and drift for weeks. Recorder
 * {@code status}/{@code stop} return
 * {@code doubles = [isRecording, elapsedSec, frameCount, sizeMB]}
 * and a bare filename as text; {@code sizeMB} is converted to bytes
 * with {@code (long) Math.round(sizeMB * 1024.0 * 1024.0)}.
 */
public final class LimelightRecorder {
    // All timeouts, file-naming values and pipeline ids live in
    // Settings.LIMELIGHT (Config/LimelightSettings.java).

    /** Per-Limelight recording state. */
    public static final class Target {
        public final String label;
        public final String host;
        final LLConnection ll;

        // volatile: written by the poller/download threads, read by the
        // OpMode loop thread. downloadPercent uses -1 as "not downloading".
        public volatile boolean recording = false;
        public volatile boolean downloading = false;
        public volatile String state = "idle";
        public volatile String recordFile = "";
        public volatile int frames = 0;
        public volatile long recordBytes = 0L;
        public volatile double downloadPercent = -1.0; // -1 = not downloading
        public volatile long downloadedBytes = 0L;
        public volatile String savedPath = "";
        public volatile long savedBytes = 0L;
        public volatile String lastError = "";

        Target(String label, String host, LLConnection ll) {
            this.label = label;
            this.host = host;
            this.ll = ll;
        }
    }

    private final Target[] targets;
    private final File saveDir;

    private volatile boolean polling = false;
    private Thread poller;

    public LimelightRecorder(Context context, File saveDir) {
        this.saveDir = saveDir;
        this.targets = new Target[] {
                new Target(Settings.LIMELIGHT.NETWORK.LL1_LABEL, Settings.LIMELIGHT.NETWORK.LL1_HOST,
                        new LLConnection(context, Settings.LIMELIGHT.NETWORK.LL1_HOST)),
                new Target(Settings.LIMELIGHT.NETWORK.LL2_LABEL, Settings.LIMELIGHT.NETWORK.LL2_HOST,
                        new LLConnection(context, Settings.LIMELIGHT.NETWORK.LL2_HOST)),
        };
    }

    public Target[] targets() {
        return targets;
    }

    public boolean anyRecording() {
        for (Target target : targets) {
            if (target.recording) return true;
        }
        return false;
    }

    public boolean anyDownloading() {
        for (Target target : targets) {
            if (target.downloading) return true;
        }
        return false;
    }

    /**
     * Selects the recorder pipeline only when the Pi is not already
     * on it. Re-selecting pipeline 1 while it is active would
     * deactivate (and stop) a running recording, so this is a no-op
     * when {@code getPipelineId() == RECORDER_ID}.
     */
    private boolean ensureRecorderPipeline(Target target) {
        if (target.ll.getPipelineId() == Settings.LIMELIGHT.PIPELINE.RECORDER_ID) {
            return true;
        }
        return target.ll.setPipeline(Settings.LIMELIGHT.PIPELINE.RECORDER_ID);
    }

    /**
     * Runs a recorder string command via {@code update(...)}. If the
     * Pi answers HTTP 503 (e.g. it rebooted and lost its pipeline
     * selection), re-syncs with {@code ping()} and re-selects
     * pipeline 1 when needed, then retries the command once.
     */
    private boolean updateWithRecovery(Target target, String command) {
        if (target.ll.update(command)) {
            return true;
        }
        String error = target.ll.getLastError();
        if (error != null && error.contains("503")) {
            target.ll.ping();
            if (target.ll.getPipelineId() != Settings.LIMELIGHT.PIPELINE.RECORDER_ID) {
                if (!target.ll.setPipeline(Settings.LIMELIGHT.PIPELINE.RECORDER_ID)) {
                    return false;
                }
            }
            return target.ll.update(command);
        }
        return false;
    }

    private static void applyStatusDoubles(Target target) {
        double[] doubles = target.ll.getDoubles();
        if (doubles != null && doubles.length > 2) {
            // Target.frames is an int (preserved public API).
            target.frames = (int) Math.round(doubles[2]);
        }
        if (doubles != null && doubles.length > 3) {
            target.recordBytes = (long) Math.round(doubles[3] * 1024.0 * 1024.0);
        }
    }

    /** Starts recording on both Limelights (fast updates; returns immediately). */
    public void startRecordingAll() {
        runInParallel((target, index) -> {
            try {
                if (!ensureRecorderPipeline(target)) {
                    target.recording = false;
                    target.state = "start failed";
                    target.lastError = "start: " + target.ll.getLastError();
                    return;
                }
                if (!updateWithRecovery(target, "start")) {
                    target.recording = false;
                    target.state = "start failed";
                    target.lastError = "start: " + target.ll.getLastError();
                    return;
                }
                String file = target.ll.getText();
                target.recording = true;
                target.state = "recording";
                target.recordFile = file == null ? "" : file;
                target.frames = 0;
                target.recordBytes = 0L;
                target.lastError = "";
            } catch (Exception e) {
                target.recording = false;
                target.state = "start failed";
                target.lastError = "start: " + e.getMessage();
            }
        });
    }

    /** Stops both recorders and starts background downloads of both files. */
    public void stopAndDownloadAll() {
        runInParallel((target, index) -> {
            try {
                if (!target.recording) {
                    // Not recording (e.g. never started, or the Pi is
                    // unplugged): skip cleanly without any network I/O.
                    target.state = "not recording";
                    return;
                }
                if (!updateWithRecovery(target, "stop")) {
                    target.recording = false;
                    target.state = "not recording";
                    target.lastError = "stop: " + target.ll.getLastError();
                    return;
                }
                target.recording = false;
                applyStatusDoubles(target);
                String file = target.ll.getText();
                if (file == null || file.isEmpty()) {
                    target.state = "stopped (no file)";
                } else {
                    target.state = "download pending";
                    target.recordFile = file;
                    // Download in the background: a long clip can take
                    // minutes, and the OpMode must stay responsive.
                    startDownload(target, file);
                }
                target.lastError = "";
            } catch (Exception e) {
                target.recording = false;
                target.state = "not recording";
                target.lastError = "stop: " + e.getMessage();
            }
        });
    }

    /** Result of {@link #clearAll()} for one Limelight. */
    public static final class ClearResult {
        public final String label;
        public final boolean ok;
        public final int deleted;
        public final long freedBytes;
        public final String error;

        ClearResult(String label, boolean ok, int deleted, long freedBytes, String error) {
            this.label = label;
            this.ok = ok;
            this.deleted = deleted;
            this.freedBytes = freedBytes;
            this.error = error == null ? "" : error;
        }
    }

    /**
     * Deletes all recorded {@code .mjpg} files on both Pis. Per-target,
     * failures isolated. A Pi that is actively recording is left alone
     * (preserving the old 409 behavior); only {@code .mjpg} files
     * returned by {@code list} are deleted, so files such as
     * {@code light-percentage.jsonl} are never touched. The Pi
     * {@code list} returns names only, so {@code freedBytes} is
     * {@code 0L}.
     */
    public ClearResult[] clearAll() {
        ClearResult[] results = new ClearResult[targets.length];
        runInParallel((target, index) -> {
            try {
                if (!ensureRecorderPipeline(target)) {
                    results[index] = new ClearResult(target.label, false, 0, 0L,
                            "clear: " + target.ll.getLastError());
                    return;
                }
                if (!updateWithRecovery(target, "status")) {
                    results[index] = new ClearResult(target.label, false, 0, 0L,
                            "clear: " + target.ll.getLastError());
                    return;
                }
                double[] status = target.ll.getDoubles();
                if (status != null && status.length > 0 && status[0] >= 0.5) {
                    results[index] = new ClearResult(target.label, false, 0, 0L,
                            "clear: recording active");
                    return;
                }
                if (!updateWithRecovery(target, "list")) {
                    results[index] = new ClearResult(target.label, false, 0, 0L,
                            "clear: " + target.ll.getLastError());
                    return;
                }
                String listing = target.ll.getText();
                int deleted = 0;
                String deleteError = "";
                if (listing != null && !listing.isEmpty()) {
                    for (String rawName : listing.split("\\n")) {
                        String fileName = rawName.trim();
                        if (fileName.isEmpty() || !fileName.endsWith(".mjpg")) {
                            continue;
                        }
                        if (updateWithRecovery(target, "delete:" + fileName)) {
                            deleted++;
                        } else {
                            deleteError = "clear: " + target.ll.getLastError();
                        }
                    }
                }
                results[index] = new ClearResult(target.label, deleteError.isEmpty(),
                        deleted, 0L, deleteError);
            } catch (Exception e) {
                results[index] = new ClearResult(target.label, false, 0, 0L,
                        "clear: " + e.getMessage());
            }
        });
        return results;
    }

    /**
     * Runs {@code work} for every target on its own short-lived daemon
     * thread and joins all of them, so both Limelights are serviced
     * concurrently and a dead/unplugged Pi never serializes the other
     * one behind its connect timeout. Each target's work must isolate
     * its own failures (try/catch inside the lambda).
     */
    private void runInParallel(BiConsumer<Target, Integer> work) {
        Thread[] workers = new Thread[targets.length];
        for (int i = 0; i < targets.length; i++) {
            final int index = i;
            final Target target = targets[i];
            Thread worker = new Thread(() -> work.accept(target, index),
                    "limelight-recorder-" + target.label);
            worker.setDaemon(true);
            workers[i] = worker;
            worker.start();
        }
        for (Thread worker : workers) {
            try {
                worker.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Starts background status polling; safe to call repeatedly. */
    public void startPolling() {
        if (polling) return;
        polling = true;
        poller = new Thread(this::pollLoop, "limelight-recorder-poll");
        poller.start();
    }

    /** Stops background status polling. */
    public void stopPolling() {
        polling = false;
        Thread thread = poller;
        poller = null;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(Settings.LIMELIGHT.THREADS.JOIN_TIMEOUT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Stops polling, and if anything is still recording, stops + downloads it. */
    public void shutdown() {
        stopPolling();
        if (anyRecording()) {
            stopAndDownloadAll();
        }
    }

    //----------------------------------------------------------------------------------------------
    // Polling
    //----------------------------------------------------------------------------------------------

    private void pollLoop() {
        while (polling) {
            // Only poll while recording and not downloading: status is
            // telemetry, and polling while a download is in flight would
            // just compete for the same USB link.
            for (Target target : targets) {
                if (target.recording && !target.downloading) {
                    pollStatus(target);
                }
            }
            try {
                Thread.sleep(Settings.LIMELIGHT.POLLING.STATUS_POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void pollStatus(Target target) {
        try {
            if (!updateWithRecovery(target, "status")) {
                target.lastError = "status: " + target.ll.getLastError();
                return;
            }
            applyStatusDoubles(target);
            String file = target.ll.getText();
            if (file != null && !file.isEmpty()) {
                target.recordFile = file;
            }
            target.lastError = "";
        } catch (Exception e) {
            target.lastError = "status: " + e.getMessage();
        }
    }

    //----------------------------------------------------------------------------------------------
    // Download
    //----------------------------------------------------------------------------------------------

    private void startDownload(Target target, String file) {
        target.downloading = true;
        target.state = "downloading";
        target.downloadPercent = 0.0;
        target.downloadedBytes = 0L;
        Thread download = new Thread(() -> download(target, file),
                "limelight-download-" + target.label);
        download.setDaemon(true);
        download.start();
    }

    private void download(Target target, String file) {
        // Name by the hub clock (UTC), not the Pi's: the Pis have no RTC.
        File destination = new File(saveDir,
                Settings.LIMELIGHT.RECORDING.FILE_NAME_PREFIX + hubTimestamp() + "-" + target.label
                        + Settings.LIMELIGHT.RECORDING.FILE_NAME_SUFFIX);
        boolean ok = target.ll.downloadFile(file, destination,
                Settings.LIMELIGHT.NETWORK.DOWNLOAD_READ_TIMEOUT_MS,
                (downloaded, total) -> {
                    target.downloadedBytes = downloaded;
                    target.downloadPercent = total > 0
                            ? 100.0 * downloaded / total : -1.0;
                });
        if (ok) {
            target.savedPath = destination.getAbsolutePath();
            target.savedBytes = destination.length();
            target.state = "saved";
            target.lastError = "";
        } else {
            if (destination.exists()) {
                destination.delete(); // don't keep a truncated file
            }
            target.state = "download failed";
            target.lastError = "download: " + target.ll.getLastError();
        }
        target.downloading = false;
        target.downloadPercent = -1.0;
    }

    private static String hubTimestamp() {
        SimpleDateFormat format = new SimpleDateFormat(Settings.LIMELIGHT.RECORDING.TIMESTAMP_FORMAT, Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }
}
