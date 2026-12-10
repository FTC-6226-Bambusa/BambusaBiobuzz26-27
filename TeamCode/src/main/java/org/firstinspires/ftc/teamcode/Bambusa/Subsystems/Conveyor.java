package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import static com.pedropathing.ivy.commands.Commands.instant;
import static com.pedropathing.ivy.pedro.PedroCommands.hold;

import android.util.Log;

import com.pedropathing.ivy.Command;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class Conveyor {
    private DcMotorEx in1;
    private Servo in2, out;
    private boolean enabled = true;

    public Conveyor(HardwareMap hardwareMap) {
        in1 = hardwareMap.tryGet(DcMotorEx.class, Settings.CONVEYOR.NAMES.in1);
        in2 = hardwareMap.tryGet(Servo.class, Settings.CONVEYOR.NAMES.in2);
        out = hardwareMap.tryGet(Servo.class, Settings.CONVEYOR.NAMES.out);
    }

    // Null case
    public Conveyor() {
        enabled = false;
    }

    // OpMode methods
    public void init(Telemetry telemetry) {
        if (!enabled) return;

        // Debugging connection
        if (Settings.CONVEYOR.DEBUG.CONNECTION) debugConnection();

        // Verifying functionality
        if (in1 == null || in2 == null || out == null) {
            enabled = false;
            return;
        }

        // Setting directions
        in1.setDirection(Settings.CONVEYOR.DIRECTIONS.in1);
        in2.setDirection(Settings.CONVEYOR.DIRECTIONS.in2);
        out.setDirection(Settings.CONVEYOR.DIRECTIONS.out);
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Reverses direction
        double direction = controls.reverse() ? -1 : 1;

        // Intake
        if (controls.intake() || direction == -1) {
            in1.setPower(Settings.CONVEYOR.SPEED.in1 * direction);
            in2.setPosition(Settings.CONVEYOR.SPEED.in2 * direction + 0.5);
        } else {
            in1.setPower(0);
            in2.setPosition(0.5);
        }

        // Pushes pollen or nectar into turret
        double outP = controls.takeout() ? Settings.CONVEYOR.SPEED.out : 0;
        out.setPosition(outP * direction + 0.5);
    }

    public void stop() {
        if (!enabled) return;
        in1.setPower(0);
        in2.setPosition(0.5);
        out.setPosition(0.5);
    }

    // Autonomous methods
    public Command enableCommand() {
        return instant(() -> {
            in1.setPower(Settings.AUTO.SUBSYSTEMS.IN1_SPEED);
            in2.setPosition(Settings.AUTO.SUBSYSTEMS.IN2_SPEED + 0.5);
        })
        .requiring(this)
        .unless(() -> !enabled);
    }

    public Command takeoutCommand() {
        return instant(() -> {
            out.setPosition(Settings.CONVEYOR.SPEED.out + 0.5);
        })
                .requiring(this)
                .unless(() -> !enabled);
    }

    public Command disableCommand() {
        return instant(() -> {
            in1.setPower(0);
            in2.setPosition(0.5);
            out.setPosition(0.5);
        })
                .requiring(this)
                .unless(() -> !enabled);
    }

    // Debugging
    private void debugConnection() {
        String myTag = Settings.CONVEYOR.DEBUG.TAG;
        Log.i(myTag, TelemetryPlus.title("CONVEYOR | CONNECTION"));
        Log.i(myTag, "IN 1 CONNECTED: " + (in1 != null));
        Log.i(myTag, "IN 2 CONNECTED: " + (in2 != null));
        Log.i(myTag, "OUT CONNECTED: " +  (out != null));
        Log.i(myTag, TelemetryPlus.separator());
    }
}
