package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import static com.pedropathing.ivy.commands.Commands.instant;
import static com.pedropathing.ivy.commands.Commands.waitMs;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.hold;

import android.util.Log;

import com.pedropathing.ivy.Command;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class Conveyor {
    
    private DcMotorEx in;
    private CRServo thru, out;
    private boolean enabled = true;

    public Conveyor(HardwareMap hardwareMap) {
        in = hardwareMap.tryGet(DcMotorEx.class, Settings.CONVEYOR.NAMES.IN);
        thru = hardwareMap.tryGet(CRServo.class, Settings.CONVEYOR.NAMES.THRU);
        out = hardwareMap.tryGet(CRServo.class, Settings.CONVEYOR.NAMES.OUT);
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
        if (in == null || thru == null || out == null) {
            enabled = false;
            return;
        }

        // Setting directions
        in.setDirection(Settings.CONVEYOR.DIRECTIONS.IN);
        thru.setDirection(Settings.CONVEYOR.DIRECTIONS.THRU);
        out.setDirection(Settings.CONVEYOR.DIRECTIONS.OUT);

        // Logging set powers
        if (Settings.CONVEYOR.DEBUG.POWER) debugPower(telemetry);
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Reverse in case things get stuck
        int direction = controls.reverse() ? -1 : 1;

        // Intake and takeout
        if (controls.intake()) enableIntake(direction); else disableIntake();
        if (controls.takeout()) enableTakeout(direction); else disableTakeout();
    }

    public void stop() {
        if (!enabled) return;
        disableIntake();
        disableTakeout();
    }

    // Autonomous methods
    public Command launchCommand() {
        return sequential(
                instant(() -> enableTakeout(1)),
                waitMs(Settings.CONVEYOR.AUTO.TAKEOUT_DELAY),
                instant(() -> enableIntake(1)),
                waitMs(Settings.CONVEYOR.AUTO.LAUNCH_DURATION)
        )
                .requiring(this)
                .unless(() -> !enabled);
    }

    public Command pollinateCommand() {
        return sequential(
                instant(() -> enableIntake(1)),
                waitMs(Settings.CONVEYOR.AUTO.FLOWER_DURATION)
        )
                .requiring(this)
                .unless(() -> !enabled);
    }

    public Command disableCommand() {
        return instant(() -> {
                    disableIntake();
                    disableTakeout();
                })
                .requiring(this)
                .unless(() -> !enabled);
    }

    
    // Utilities
    private void enableIntake(int direction) {
        in.setPower(Settings.CONVEYOR.SPEED.IN * direction);
        thru.setPower(Settings.CONVEYOR.SPEED.THRU * direction);
    }
    
    private void disableIntake() {
        in.setPower(0);
        thru.setPower(0);
    }

    private void enableTakeout(int direction) {
        out.setPower(Settings.CONVEYOR.SPEED.OUT * direction);
    }

    private void disableTakeout() {
        out.setPower(0);
    }

    // Debugging
    private void debugConnection() {
        String myTag = Settings.CONVEYOR.DEBUG.TAG;
        Log.i(myTag, TelemetryPlus.title("CONVEYOR | CONNECTION"));
        Log.i(myTag, "IN 1 CONNECTED: " + (in != null));
        Log.i(myTag, "IN 2 CONNECTED: " + (thru != null));
        Log.i(myTag, "OUT CONNECTED: " +  (out != null));
        Log.i(myTag, TelemetryPlus.separator());
    }

    private void debugPower(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("CONVEYOR | POWER"), "").setRetained(true);
        telemetry.addData("IN: ", in.getPower()).setRetained(true);
    }
}
