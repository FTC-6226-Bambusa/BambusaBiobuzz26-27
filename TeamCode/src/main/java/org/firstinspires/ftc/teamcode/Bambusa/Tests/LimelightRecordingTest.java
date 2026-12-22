package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LimelightRecorder;

import java.io.File;
import java.util.Locale;

/**
 * Video recording test: records from <b>both</b> Limelights at once and
 * saves the footage to the hub.
 *
 * Recording happens on the Pis (see {@link LimelightRecorder}); this
 * OpMode only controls it and downloads the finished files over the USB
 * Ethernet link. Recordings are MJPEG (back-to-back JPEG frames,
 * 1280x720 @ 15 fps) — playable in VLC/mpv, and remuxable/transcodable
 * with ffmpeg on a PC.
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
 */
@TeleOp(name = "Limelight Recording Test", group = "Test")
public class LimelightRecordingTest extends LinearOpMode {
    private LimelightRecorder recorder;
    private File saveDir;
    private boolean xWasPressed = false;

    @Override
    public void runOpMode() {
        saveDir = new File(hardwareMap.appContext.getExternalFilesDir("recordings"), "");
        saveDir.mkdirs();
        recorder = new LimelightRecorder(hardwareMap.appContext, saveDir);

        telemetry.addLine("Recording starts on Start. X: stop + download / start.");
        telemetry.addData("Save dir", saveDir.getAbsolutePath());
        for (LimelightRecorder.Target target : recorder.targets()) {
            telemetry.addData(target.label + " Camera", "http://" + target.host + ":8080/record/status");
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
                sleep(50);
            }
        } finally {
            recorder.shutdown();
        }
    }

    private void toggleRecording() {
        if (recorder.anyRecording()) {
            recorder.stopAndDownloadAll();
        } else if (!recorder.anyDownloading()) {
            recorder.startRecordingAll();
        }
    }
}
