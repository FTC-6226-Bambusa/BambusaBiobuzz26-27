package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import static com.pedropathing.ivy.commands.Commands.instant;

import android.util.Log;

import com.pedropathing.ivy.Command;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;

public class FlowerRod {
    private Servo left, right;
    private boolean enabled = true;

    public FlowerRod(HardwareMap hardwareMap) {
        left = hardwareMap.tryGet(Servo.class, Settings.FLOWER_ROD.NAMES.left);
        right = hardwareMap.tryGet(Servo.class, Settings.FLOWER_ROD.NAMES.right);
    }

    public FlowerRod() {
        enabled = false;
    }

    // OpMode methods
    public void init(Telemetry telemetry) {
        // Debugging connection
        if (Settings.FLOWER_ROD.DEBUG.CONNECTION) debugConnection();

        // Verifying functionality
        if (left == null || right == null) {
            enabled = false;
            return;
        }

        // Setting target at start
        setTarget(Settings.FLOWER_ROD.POSITION.UP);
        if (Settings.FLOWER_ROD.DEBUG.POSITION) debugPosition(telemetry);
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Enabling and disabling
        if (controls.rodDown()) enable();
        if (controls.rodUp()) disable();
    }

    public void stop() {
        // Nothing to stop here yet
    }

    // Auto methods
    public Command rodDown() {
        return instant(this::enable)
                .requiring(this)
                .unless(() -> !enabled);
    }

    public Command rodUp() {
        return instant(this::disable)
                .requiring(this)
                .unless(() -> !enabled);
    }

    // Utilities
    public void enable() {
        setTarget(Settings.FLOWER_ROD.POSITION.DOWN);
    }

    public void disable() {
        setTarget(Settings.FLOWER_ROD.POSITION.UP);
    }

    private void setTarget(double target) {
        if (!enabled) return;
        left.setPosition(target);
        right.setPosition(target);
    }

    // Debugging
    private void debugConnection() {
        String myTag = Settings.FLOWER_ROD.DEBUG.TAG;
        Log.i(myTag, TelemetryPlus.title("FLOWER ROD | CONNECTION"));
        Log.i(myTag, "Left: " + (left != null));
        Log.i(myTag, "Right: " + (right != null));
        Log.i(myTag, TelemetryPlus.separator());
    }

    private void debugPosition(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("FLOWER ROD | POSITION"), "").setRetained(true);
        telemetry.addData("LEFT CMD: ", () -> left.getPosition()).setRetained(true);
        telemetry.addData("RIGHT CMD: ", () -> right.getPosition()).setRetained(true);
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }
}