package org.firstinspires.ftc.teamcode.Bambusa.TeleOps;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.LimelightRecorder;

import java.io.File;

/**
 * Cleanup mode, sitting next to the teleops on the Driver Station.
 *
 * Pressing <b>Start</b> deletes all recorded videos from both
 * Limelights (via {@code POST /record/clear} on each Pi) and empties
 * the hub's downloaded recordings folder
 * ({@code getExternalFilesDir("recordings")}). Results show in
 * telemetry; press Stop when done. Nothing is deleted merely by
 * selecting the mode — only by pressing Start.
 *
 * A Pi that is mid-recording refuses the clear (409) and is left
 * alone; the other Pi and the hub are still cleared. The Pis must
 * have the recording-capable {@code camstream.py} deployed
 * ({@code ~/deploy-recorder.sh}).
 *
 * <p>Order: Pis first (they need the link), then the hub folder
 * (local, so it can't fail from the link).
 */
@TeleOp(name = "Clear Recordings", group = "TeleOp")
public class ClearRecordings extends LinearOpMode {
    @Override
    public void runOpMode() {
        telemetry.addLine("Start deletes ALL recordings on both Limelights");
        telemetry.addLine("and empties the hub recordings folder.");
        telemetry.update();

        waitForStart();
        if (isStopRequested()) return;

        File saveDir = new File(hardwareMap.appContext.getExternalFilesDir(Settings.LIMELIGHT.RECORDING.SAVE_DIR_NAME), "");
        LimelightRecorder recorder = new LimelightRecorder(hardwareMap.appContext, saveDir);

        telemetry.addLine("Clearing...");
        telemetry.update();

        LimelightRecorder.ClearResult[] piResults = recorder.clearAll();

        int hubDeleted = 0;
        long hubFreed = 0L;
        if (saveDir.isDirectory()) {
            File[] files = saveDir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) {
                        // Measure before deleting, or the freed-bytes
                        // total is always 0.
                        long size = file.length();
                        if (file.delete()) {
                            hubDeleted++;
                            hubFreed += size;
                        }
                    }
                }
            }
        }

        telemetry.addLine("Done. Press Stop.");
        for (LimelightRecorder.ClearResult result : piResults) {
            if (result.ok) {
                telemetry.addData(result.label + " (Pi)",
                        String.format("%d files deleted, %d bytes freed",
                                result.deleted, result.freedBytes));
            } else {
                telemetry.addData(result.label + " (Pi)", "FAILED: " + result.error);
            }
        }
        telemetry.addData("Hub recordings",
                String.format("%d files deleted, %d bytes freed", hubDeleted, hubFreed));
        telemetry.update();

        while (opModeIsActive()) {
            telemetry.update();
            sleep(Settings.LIMELIGHT.POLLING.IDLE_LOOP_INTERVAL_MS);
        }
    }
}
