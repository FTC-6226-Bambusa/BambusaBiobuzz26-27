package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import android.util.Log;

import com.qualcomm.hardware.limelightvision.LLResult;
import com.qualcomm.hardware.limelightvision.LLResultTypes;
import com.qualcomm.hardware.limelightvision.Limelight3A;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.PID;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.opencv.core.Point3;

import java.util.List;

public class Turret {
    // Vision
    private Limelight3A cam;

    // Turret
    private DcMotorEx aim, launch;
    private PID aimPID, launchPID;

    private boolean enabled = true;

    public Turret(HardwareMap hardwareMap) {
        // Vision
        cam = hardwareMap.get(Limelight3A.class, Settings.TURRET.NAMES.CAM);

        // Turret mechanisms
        aim = hardwareMap.tryGet(DcMotorEx.class, Settings.TURRET.NAMES.AIM);
        launch = hardwareMap.tryGet(DcMotorEx.class, Settings.TURRET.NAMES.LAUNCH);
    }

    public Turret() {
        enabled = false;
    }

    // OpMode methods
    public void init(Telemetry telemetry) {
        if (!enabled) return;

        // Verifying functionality
        if (Settings.TURRET.DEBUG.CONNECTION) debugConnection();

        // Camera is left unchecked intentionally. Defaults to odometry.
        if (aim == null || launch == null) {
            enabled = false;
            return;
        }

        // Setting directions
        aim.setDirection(Settings.TURRET.DIRECTIONS.AIM);
        launch.setDirection(Settings.TURRET.DIRECTIONS.LAUNCH);

        // Installing PIDF values
        aimPID = new PID(aim, Settings.TURRET.PIDF.AIM);
        launchPID = new PID(aim, Settings.TURRET.PIDF.LAUNCH);

        // Debugs
        if (Settings.TURRET.DEBUG.AIM_POSITION)     debugAimPosition(telemetry);
        if (Settings.TURRET.DEBUG.LAUNCH_VELOCITY)  debugLaunchVelocity(telemetry);
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Enabling launch
        if (controls.shoot()) enableLaunch();

        // Checks whether the limelight sees any april tags by using findHivePose
        // If it can use the limelights to find, then use aimLL
        // Else, use aimOdo
    }

    // Utilities
    private void enableLaunch() {
        launchPID.setVelocity(Settings.TURRET.SPEED.LAUNCH_SPEED);
    }

    private void aimLL(double feedforward) {
        // Use find hive pose function
        // Use aimAt position
    }

    private void aimOdo(double feedforward) {
        // Use odometry to find hive center
    }

    private void aimAt(Point3 pos, double feedforward) {
        // Calculate center of turret pose (subtract limelight displacement through known position)
        // Use atan2 to find correct angle for center of the hive and center of turret
        // Use PIDF to aim at that angle
    }

    private Point3 findHivePose(List<LLResultTypes.FiducialResult> results) {
        // Filter results based off alliance color
        // Filter results based off orientation (only right side up used)
        // Take filtered results and use their poses to find the center of the hive

        // Returns null if no good results were found to be able to locate hive pose
        return null;
    }

    // Debugging
    private void debugConnection() {
        String myTag = Settings.TURRET.DEBUG.TAG;
        Log.i(myTag, "Camera Connected: "   + (cam != null));
        Log.i(myTag, "Aim Connected: "      + (aim != null));
        Log.i(myTag, "Launch Connected: "   + (launch != null));
    }

    private void debugAimPosition(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("TURRET | AIM POS"), "").setRetained(true);
        telemetry.addData("Aim Position: ", () -> aim.getCurrentPosition());
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }

    private void debugLaunchVelocity(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("TURRET | LAUNCH VEL"), "").setRetained(true);
        telemetry.addData("Launch Velocity: ", () -> launch.getVelocity());
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }
}
