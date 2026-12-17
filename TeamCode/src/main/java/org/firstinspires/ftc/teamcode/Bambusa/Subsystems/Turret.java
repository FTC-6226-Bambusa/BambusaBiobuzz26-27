package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import android.util.Log;

import androidx.core.math.MathUtils;

import com.qualcomm.hardware.limelightvision.Limelight3A;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.PIDF;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;

public class Turret {
    // Vision
    private Limelight3A cam;

    // Turret
    private DcMotorEx aim, launch;
    private PIDF aimPIDF, launchPIDF;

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
        aimPIDF     = new PIDF(aim, Settings.TURRET.PIDF.AIM);
        launchPIDF  = new PIDF(aim, Settings.TURRET.PIDF.LAUNCH);

        // Debugs
        if (Settings.TURRET.DEBUG.AIM_POSITION)     debugAimPosition(telemetry);
        if (Settings.TURRET.DEBUG.LAUNCH_VELOCITY)  debugLaunchVelocity(telemetry);
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Enabling launch
        if (controls.nothing()) enableLaunch();

        // TODO:
        //      1. Use odometry at first to set shooter to correct general position, at first, based off if the hive is tipped.
        //      2. If the limelight sees the correct april tags, those coordinates will be used for more accurate shooting than the odo.
        //      3. Send the pose of the spot being aimed at relative to the robot, and use it to shoot.
        //              - When shooting, use feedforward to counter robot chassis movement
        //              - Use calculus to calculate how ∆pose will equate to ∆angle.
    }

    public void stop() {
        if (!enabled) return;
    }

    // Utilities
    private void enableLaunch() {
        launchPIDF.setVelocity(Settings.TURRET.SPEED.LAUNCH_SPEED);
    }

    private void aim(double x, double y, double z) {
        // Do calculation here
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
