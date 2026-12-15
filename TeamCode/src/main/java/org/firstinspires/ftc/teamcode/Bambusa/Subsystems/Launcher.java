package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import static com.pedropathing.ivy.commands.Commands.infinite;
import static com.pedropathing.ivy.commands.Commands.instant;

import android.util.Log;

import com.pedropathing.ivy.Command;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.robotcore.external.navigation.CurrentUnit;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.PIDF;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class Launcher {
    private DcMotorEx left, right;
    private PIDF leftPIDF, rightPIDF;
    private boolean enabled = true;

    public Launcher(HardwareMap hardwareMap) {
        left = hardwareMap.tryGet(DcMotorEx.class, Settings.LAUNCHER.NAMES.LEFT_MOTOR);
        right = hardwareMap.tryGet(DcMotorEx.class, Settings.LAUNCHER.NAMES.RIGHT_MOTOR);
    }

    // Null case
    public Launcher() {
        enabled = false;
    }

    // OpMode methods
    public void init(Telemetry telemetry) {
        if (!enabled) return;
        if (Settings.LAUNCHER.DEBUG.CONNECTION) debugConnection();

        // Motor is disconnected to kill launcher without giving the rest of the robot a stroke
        if (left == null || right == null) {
            enabled = false;
            return;
        }

        // Setting directions
        left.setDirection(Settings.LAUNCHER.DIRECTIONS.LEFT_MOTOR);
        right.setDirection(Settings.LAUNCHER.DIRECTIONS.RIGHT_MOTOR);

        // Installing PIDF settings
        double p = Settings.LAUNCHER.PIDF.p;
        double i = Settings.LAUNCHER.PIDF.i;
        double d = Settings.LAUNCHER.PIDF.d;
        double f = Settings.LAUNCHER.PIDF.f;

        leftPIDF = new PIDF(left, p, i, d, f);
        rightPIDF = new PIDF(right, p, i, d, f);

        // Debugging
        if (Settings.LAUNCHER.DEBUG.POWER) debugPower(telemetry);
        if (Settings.LAUNCHER.DEBUG.VELOCITY) debugVelocity(telemetry);
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Launching
        if (controls.shoot()) enable(); else disable();
    }

    public void stop() {
        if (!enabled) return;
        disable();
    }

    // Autonomous methods
    public Command enableCommand() {
        return instant(() -> sustainPIDFCommand().schedule())
                .unless(() -> !enabled);
    }

    public Command disableCommand() {
        return instant(this::disable)
                .requiring(this)
                .unless(() -> !enabled);
    }

    private Command sustainPIDFCommand() {
        return infinite(this::enable).requiring(this);
    }

    // Utilities
    private void enable() {
        setVelocity(Settings.LAUNCHER.SPEED.NORMAL);
    }

    private void disable() {
        left.setPower(0);
        right.setPower(0);
    }

    private void setVelocity(double power) {
        leftPIDF.setVelocity(power);
        rightPIDF.setVelocity(power);
    }

    // Debugging
    private void debugConnection() {
        String myTag = Settings.LAUNCHER.DEBUG.TAG;
        Log.i(myTag, "Left Connected: " + (left != null));
        Log.i(myTag, "Right Connected: " + (right != null));
    }

    private void debugPower(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("LAUNCHER | POWER"), "").setRetained(true);
        telemetry.addData("Left Power: ", () -> left.getPower());
        telemetry.addData("Right Power: ", () -> right.getPower());
        telemetry.addData(TelemetryPlus.separator(), "\n").setRetained(true);
    }

    private void debugVelocity(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("LAUNCHER | VELOCITY"), "").setRetained(true);
        telemetry.addData("Left Velocity: ", () -> left.getVelocity());
        telemetry.addData("Right Velocity: ", () -> right.getVelocity());
        telemetry.addData(TelemetryPlus.separator(), "\n").setRetained(true);
    }
}