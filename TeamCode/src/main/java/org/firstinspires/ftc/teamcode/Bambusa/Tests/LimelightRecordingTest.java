package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LimelightRecorder;

import java.io.File;
import java.util.Locale;

/**
 * Video recording test: records from <b>both</b> Limelights at once and
 * saves the footage to the hub.
 *
 * Recording happens autonomously on the Pis at ~15 fps via the
 * recorder pipeline on the single {@code :8080} server (see
 * {@link LimelightRecorder}); this OpMode only starts/stops it,
 * polls status for Telemetry, and downloads the finished files over
 * the USB Ethernet link. Recordings are MJPEG (back-to-back JPEG
 * frames) — playable in VLC/mpv, and remuxable/transcodable with
 * ffmpeg on a PC.
 *
 * Flow: starting the OpMode starts recording on both Limelights.
 * Pressing gamepad 1 <b>X</b> stops both recorders and downloads both
 * files to the app-specific recordings directory
 * ({@code getExternalFilesDir("recordings")}); pressing X again
 * restarts recording. Stopping the OpMode also stops both recorders
 * and downloads both files (in background threads).
 *
 * Errors are isolated per target: one Limelight failing does not stop
 * the other from recording or downloading.
 *
 * <p><b>Why Stop also stops.</b> The Driver Station may have no physical
 * gamepad paired, so the X toggle might never fire. Stopping the
 * OpMode is the one reliable signal, so {@code stop()} also stops and
 * downloads — recordings are never left running on a Pi by accident.
 */
@TeleOp(name = "Limelight Recording Test", group = "Test")
public class LimelightRecordingTest extends LinearOpMode {
    private LimelightRecorder recorder;
    private File saveDir;
    private boolean xWasPressed = false;

    @Override
    public void runOpMode() {
        // App-specific external storage: no storage permission needed,
        // and the files are easy to pull with adb.
        saveDir = new File(hardwareMap.appContext.getExternalFilesDir(Settings.LIMELIGHT.RECORDING.SAVE_DIR_NAME), "");
        saveDir.mkdirs();
        recorder = new LimelightRecorder(hardwareMap.appContext, saveDir);

        telemetry.addLine("Recording starts on Start. X: stop + download / start.");
        telemetry.addData("Save dir", saveDir.getAbsolutePath());
        for (LimelightRecorder.Target target : recorder.targets()) {
            telemetry.addData(target.label + " Camera", "http://" + target.host + ":"
                    + Settings.LIMELIGHT.NETWORK.CAMERA_PORT + Settings.LIMELIGHT.ENDPOINTS.PING);
        }
        telemetry.update();

        waitForStart();
        if (isStopRequested()) return;

        recorder.startPolling();
        recorder.startRecordingAll();

        try {
            while (opModeIsActive()) {
                boolean xPressed = gamepad1.x;
                if (xPressed && !xWasPressed) {
                    toggleRecording();
                }
                xWasPressed = xPressed;

                telemetry.addLine("X: stop + download / start recording");
                for (LimelightRecorder.Target target : recorder.targets()) {
                    telemetry.addData(target.label + " State", target.state);
                    telemetry.addData(target.label + " Record file", target.recordFile);
                    telemetry.addData(target.label + " Frames", target.frames);
                    telemetry.addData(target.label + " Record bytes", target.recordBytes);
                    if (target.downloading) {
                        telemetry.addData(target.label + " Download",
                                String.format(Locale.US, "%.1f%% (%d bytes)",
                                        target.downloadPercent, target.downloadedBytes));
                    } else {
                        telemetry.addData(target.label + " Download", "—");
                    }
                    telemetry.addData(target.label + " Saved",
                            target.savedPath.isEmpty() ? "—" : target.savedPath);
                    telemetry.addData(target.label + " Last error", target.lastError);
                }
                telemetry.update();
                sleep(Settings.LIMELIGHT.POLLING.TELEMETRY_INTERVAL_MS);
            }
        } finally {
            recorder.shutdown();
        }
    }

    private void toggleRecording() {
        // Rising edge only (the caller tracks xWasPressed): a held X
        // must not toggle every loop iteration. Never restart while a
        // download is still running.
        if (recorder.anyRecording()) {
            recorder.stopAndDownloadAll();
        } else if (!recorder.anyDownloading()) {
            recorder.startRecordingAll();
        }
    }
}
