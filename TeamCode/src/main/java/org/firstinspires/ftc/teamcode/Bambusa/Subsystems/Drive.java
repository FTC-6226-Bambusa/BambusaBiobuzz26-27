package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import android.util.Log;

import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.IMU;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.CurrentUnit;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.MathPlus;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class Drive {
    private IMU imu;
    private DcMotorEx fl, fr, bl, br;

    private double headingOffset = 0;
    private boolean enabled = true;

    public Drive(HardwareMap hardwareMap) {
        // Wheel motors
        fl = hardwareMap.tryGet(DcMotorEx.class, Settings.DRIVE.NAMES.FL);
        bl = hardwareMap.tryGet(DcMotorEx.class, Settings.DRIVE.NAMES.BL);
        fr = hardwareMap.tryGet(DcMotorEx.class, Settings.DRIVE.NAMES.FR);
        br = hardwareMap.tryGet(DcMotorEx.class, Settings.DRIVE.NAMES.BR);

        // IMU
        imu = hardwareMap.tryGet(IMU.class, Settings.DRIVE.NAMES.IMU);
    }

    // Null case
    public Drive() {
        enabled = false;
    }

    // OpMode methods
    public void init(Telemetry telemetry) {
        if (!enabled) return;

        // Debugging connection
        if (Settings.DRIVE.DEBUG.CONNECTION) debugConnection();

        // Verifying functionality
        if (fl == null || fr == null || br == null || bl == null) {
            enabled = false;
            return;
        }

        // Debugging power consumption
        if (Settings.DRIVE.DEBUG.POWER) debugPowerConsumption(telemetry);

        // Setting motor directions
        fl.setDirection(Settings.DRIVE.DIRECTIONS.FL);
        fr.setDirection(Settings.DRIVE.DIRECTIONS.FR);
        bl.setDirection(Settings.DRIVE.DIRECTIONS.BL);
        br.setDirection(Settings.DRIVE.DIRECTIONS.BR);

        // Setting brake behavior
        fl.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        fr.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        bl.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        br.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        // Resetting IMU
        if (Settings.SYSTEM.USE_FIELD_CENTRIC && imu != null) {
            imu.initialize(new IMU.Parameters(Settings.DRIVE.DIRECTIONS.IMU));
            imu.resetYaw();
        }
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Disables driving for follower holding
        if ((controls.holdPosition() || controls.moveToAim()) && Settings.SYSTEM.USE_PATHER) return;

        // Smooth speed scale
        double finalSpeed = MathPlus.lerp(
                Settings.DRIVE.SPEED.normalSpeed,
                Settings.DRIVE.SPEED.boostSpeed,
                controls.boost()
        );

        double y  = controls.forward() * finalSpeed;
        double x  = controls.strafe()  * finalSpeed * Settings.DRIVE.SPEED.strafeCorrection;
        double rx = controls.turn()    * Settings.DRIVE.SPEED.turnSpeed;

        // IMU
        double rawHeading = imu.getRobotYawPitchRollAngles().getYaw(AngleUnit.RADIANS);
        if (controls.resetYaw()) headingOffset = rawHeading;
        double botHeading = Settings.SYSTEM.USE_FIELD_CENTRIC ? headingOffset - rawHeading : 0;

        // Field-centric rotation
        double rotX = x * Math.cos(botHeading) - y * Math.sin(botHeading);
        double rotY = x * Math.sin(botHeading) + y * Math.cos(botHeading);

        // Power calculation
        double frontLeftPower  = rotY + rotX + rx;
        double backLeftPower   = rotY - rotX + rx;
        double frontRightPower = rotY - rotX - rx;
        double backRightPower  = rotY + rotX - rx;

        // Dynamic normalization
        double max = Math.max(
                Math.abs(frontLeftPower),
                Math.max(Math.abs(backLeftPower),
                Math.max(Math.abs(frontRightPower),
                Math.max(Math.abs(backRightPower), 1.0)))
        );

        frontLeftPower  /= max;
        backLeftPower   /= max;
        frontRightPower /= max;
        backRightPower  /= max;

        // Apply power directly
        fl.setPower(frontLeftPower);
        bl.setPower(backLeftPower);
        fr.setPower(frontRightPower);
        br.setPower(backRightPower);
    }

    public void stop() {
        if (!enabled) return;
        fl.setPower(0);
        fr.setPower(0);
        br.setPower(0);
        bl.setPower(0);
    }

    // Debugging
    private void debugConnection() {
        String myTag = Settings.DRIVE.DEBUG.TAG;
        Log.i(myTag, TelemetryPlus.title("DRIVE | CONNECTION"));
        Log.i(myTag, "Front Left Connected: " + (fl != null));
        Log.i(myTag, "Front Right Connected: " + (fr != null));
        Log.i(myTag, "Back Left Connected: " + (bl != null));
        Log.i(myTag, "Back Left Connected: " + (br != null));
        Log.i(myTag, TelemetryPlus.separator());
    }

    private void debugPowerConsumption(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("DRIVE | POWER CONSUMPTION"), "").setRetained(true);
        telemetry.addData("Total Power: ", () ->
                fl.getCurrent(CurrentUnit.AMPS) +
                fr.getCurrent(CurrentUnit.AMPS) +
                bl.getCurrent(CurrentUnit.AMPS) +
                br.getCurrent(CurrentUnit.AMPS));
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }
}
