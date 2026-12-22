package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import android.content.Context;

import java.io.File;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Controls and downloads video recordings from both Limelights.
 *
 * Recording happens on the Pis (each {@code camstream.py} tees frames
 * out of its live MJPEG pipeline into a {@code .mjpg} file); this class
 * only starts/stops recorders and downloads the finished files over the
 * USB Ethernet link. Recordings are MJPEG (1280x720 @ 15 fps).
 *
 * All network I/O that can block is done off the caller's thread:
 * status polling runs on a background thread, downloads run on
 * per-target daemon threads. {@link #startRecordingAll()} /
 * {@link #stopAndDownloadAll()} only issue the fast start/stop POSTs
 * and return immediately, so OpModes can call them from
 * {@code loop()} / {@code stop()} without stalling.
 */
public final class LimelightRecorder {
    private static final long STATUS_POLL_MS = 1000L;
    private static final int DOWNLOAD_READ_TIMEOUT_MS = 30_000;

    /** Per-Limelight recording state. */
    public static final class Target {
        public final String label;
        public final String host;
        final LimelightConnection usb;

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

        Target(String label, String host, LimelightConnection usb) {
            this.label = label;
            this.host = host;
            this.usb = usb;
        }
    }

    private final Target[] targets;
    private final File saveDir;

    private volatile boolean polling = false;
    private Thread poller;

    public LimelightRecorder(Context context, File saveDir) {
        this.saveDir = saveDir;
        this.targets = new Target[] {
                new Target("LL1", LimelightConnection.LIMELIGHT_1_HOST,
                        new LimelightConnection(context, LimelightConnection.LIMELIGHT_1_HOST)),
                new Target("LL2", LimelightConnection.LIMELIGHT_2_HOST,
                        new LimelightConnection(context, LimelightConnection.LIMELIGHT_2_HOST)),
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

    /** Starts recording on both Limelights (fast POSTs; returns immediately). */
    public void startRecordingAll() {
        for (Target target : targets) {
            try {
                String body = target.usb.postJsonForBody(
                        new URL(target.usb.cameraBase() + "/record/start"), "{}");
                String file = extractJsonString(body, "file");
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
        }
    }

    /** Stops both recorders and starts background downloads of both files. */
    public void stopAndDownloadAll() {
        for (Target target : targets) {
            String file;
            try {
                String body = target.usb.postJsonForBody(
                        new URL(target.usb.cameraBase() + "/record/stop"), "{}");
                file = extractJsonString(body, "file");
            } catch (Exception e) {
                // A 409 ("not recording") or a dead link: no file to fetch.
                target.recording = false;
                target.state = "not recording";
                target.lastError = "stop: " + e.getMessage();
                continue;
            }
            target.recording = false;
            target.state = "download pending";
            if (file == null || file.isEmpty()) {
                target.state = "stopped (no file)";
            } else {
                target.recordFile = file;
                startDownload(target, file);
            }
        }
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

    /** Deletes all recorded files on both Pis. Per-target, failures isolated. */
    public ClearResult[] clearAll() {
        ClearResult[] results = new ClearResult[targets.length];
        for (int i = 0; i < targets.length; i++) {
            Target target = targets[i];
            try {
                String body = target.usb.postJsonForBody(
                        new URL(target.usb.cameraBase() + "/record/clear"), "{}");
                Integer deleted = extractJsonInt(body, "deleted");
                Long freed = extractJsonLong(body, "freed_bytes");
                results[i] = new ClearResult(target.label, true,
                        deleted == null ? -1 : deleted,
                        freed == null ? -1L : freed, "");
            } catch (Exception e) {
                results[i] = new ClearResult(target.label, false, -1, -1L,
                        "clear: " + e.getMessage());
            }
        }
        return results;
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
                thread.join(1000L);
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
            for (Target target : targets) {
                if (target.recording && !target.downloading) {
                    pollStatus(target);
                }
            }
            try {
                Thread.sleep(STATUS_POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void pollStatus(Target target) {
        try {
            String body = new String(target.usb.getBytes(
                    new URL(target.usb.cameraBase() + "/record/status")),
                    StandardCharsets.UTF_8);
            String file = extractJsonString(body, "file");
            if (file != null) {
                target.recordFile = file;
            }
            Integer frames = extractJsonInt(body, "frames");
            if (frames != null) {
                target.frames = frames;
            }
            Long bytes = extractJsonLong(body, "bytes");
            if (bytes != null) {
                target.recordBytes = bytes;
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
        File destination = new File(saveDir,
                "rec-" + hubTimestamp() + "-" + target.label + ".mjpg");
        try {
            String encoded = URLEncoder.encode(file, "UTF-8").replace("+", "%20");
            target.usb.downloadToFile(
                    new URL(target.usb.cameraBase() + "/recordings/" + encoded),
                    destination,
                    DOWNLOAD_READ_TIMEOUT_MS,
                    (downloaded, total) -> {
                        target.downloadedBytes = downloaded;
                        target.downloadPercent = total > 0
                                ? 100.0 * downloaded / total : -1.0;
                    });
            target.savedPath = destination.getAbsolutePath();
            target.savedBytes = destination.length();
            target.state = "saved";
            target.lastError = "";
        } catch (Exception e) {
            if (destination.exists()) {
                destination.delete(); // don't keep a truncated file
            }
            target.state = "download failed";
            target.lastError = "download: " + e.getMessage();
        } finally {
            target.downloading = false;
            target.downloadPercent = -1.0;
        }
    }

    private static String hubTimestamp() {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }

    //----------------------------------------------------------------------------------------------
    // Helpers
    //----------------------------------------------------------------------------------------------

    /** Extracts a top-level string value from a flat JSON object, or null. */
    public static String extractJsonString(String json, String key) {
        if (json == null) return null;
        String needle = "\"" + key + "\"";
        int keyIndex = json.indexOf(needle);
        if (keyIndex < 0) return null;
        int colon = json.indexOf(':', keyIndex + needle.length());
        if (colon < 0) return null;
        int quote = json.indexOf('"', colon + 1);
        if (quote < 0) return null;
        int end = json.indexOf('"', quote + 1);
        return end < 0 ? null : json.substring(quote + 1, end);
    }

    /** Extracts a top-level integer value from a flat JSON object, or null. */
    public static Integer extractJsonInt(String json, String key) {
        Long value = extractJsonLong(json, key);
        return value == null ? null : value.intValue();
    }

    /** Extracts a top-level integer value from a flat JSON object, or null. */
    public static Long extractJsonLong(String json, String key) {
        if (json == null) return null;
        String needle = "\"" + key + "\"";
        int keyIndex = json.indexOf(needle);
        if (keyIndex < 0) return null;
        int colon = json.indexOf(':', keyIndex + needle.length());
        if (colon < 0) return null;
        int start = colon + 1;
        while (start < json.length() && json.charAt(start) == ' ') {
            start++;
        }
        int end = start;
        while (end < json.length()
                && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-')) {
            end++;
        }
        if (end == start) return null;
        try {
            return Long.parseLong(json.substring(start, end));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
