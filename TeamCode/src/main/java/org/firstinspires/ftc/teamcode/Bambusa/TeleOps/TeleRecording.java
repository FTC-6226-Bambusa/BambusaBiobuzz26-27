package org.firstinspires.ftc.teamcode.Bambusa.TeleOps;

import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LimelightRecorder;

import java.io.File;
import java.util.Locale;

/**
 * "goated teleop" plus Limelight video recording.
 *
 * Identical driving/mechanism behavior to {@link Tele} (same
 * {@code Preparation}, {@code Controls}, and {@code Robot}); the only
 * additions are recording from both Limelights:
 *
 * <ul>
 *   <li>Recording starts on both Limelights when the OpMode starts.</li>
 *   <li>Gamepad 1 <b>X</b> stops both recorders and downloads both
 *       files to {@code getExternalFilesDir("recordings")}; pressing
 *       X again restarts recording.</li>
 *   <li>Stopping the OpMode also stops both recorders and downloads
 *       both files (in background threads).</li>
 * </ul>
 *
 * All recording network I/O runs on background threads (see
 * {@link LimelightRecorder}), so driving is never stalled. Recordings
 * are MJPEG files recorded autonomously on the Pis at ~15 fps via the
 * recorder pipeline on the single {@code :8080} server; the Hub only
 * starts/stops and polls status for the REC telemetry below.
 *
 * <p>Only {@code start()} begins recording — merely selecting the mode
 * (which calls {@code init()}) records nothing.
 */
@TeleOp(name = "goated teleop (recording)", group = "TeleOp")
public class TeleRecording extends Tele {
    private LimelightRecorder recorder;
    private boolean xWasPressed = false;

    @Override
    public void init() {
        super.init();
        File saveDir = new File(hardwareMap.appContext.getExternalFilesDir(Settings.LIMELIGHT.RECORDING.SAVE_DIR_NAME), "");
        saveDir.mkdirs();
        recorder = new LimelightRecorder(hardwareMap.appContext, saveDir);
    }

    @Override
    public void start() {
        super.start();
        recorder.startPolling();
        recorder.startRecordingAll();
    }

    @Override
    public void loop() {
        // super.loop() does the driving; this only watches the X toggle
        // and prints REC telemetry.
        super.loop();

        boolean xPressed = gamepad1.x;
        if (xPressed && !xWasPressed) {
            if (recorder.anyRecording()) {
                recorder.stopAndDownloadAll();
            } else if (!recorder.anyDownloading()) {
                recorder.startRecordingAll();
            }
        }
        xWasPressed = xPressed;

        telemetry.addLine("REC: X = stop + download / start");
        for (LimelightRecorder.Target target : recorder.targets()) {
            if (target.downloading) {
                telemetry.addData("REC " + target.label,
                        String.format(Locale.US, "downloading %.1f%% (%d bytes)",
                                target.downloadPercent, target.downloadedBytes));
            } else if (target.recording) {
                telemetry.addData("REC " + target.label,
                        String.format(Locale.US, "recording %d frames (%d bytes)",
                                target.frames, target.recordBytes));
            } else {
                telemetry.addData("REC " + target.label,
                        target.state + (target.savedPath.isEmpty() ? ""
                                : " -> " + target.savedPath));
            }
        }
        telemetry.update();
    }

    @Override
    public void stop() {
        super.stop();
        // Safety net: if X was never pressed, still stop + download.
        recorder.shutdown();
    }
}
