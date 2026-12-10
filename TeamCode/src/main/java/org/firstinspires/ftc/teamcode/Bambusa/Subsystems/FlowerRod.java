package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import android.util.Log;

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
        if (!enabled) return;
        if (Settings.FLOWER_ROD.DEBUG.CONNECTION) debugConnection();
        enabled = left == null || right == null;
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Opening and closing
        if (controls.flower()) {
            left.setPosition(Settings.FLOWER_ROD.POSITION.OPEN);
            right.setPosition(Settings.FLOWER_ROD.POSITION.OPEN);
        } else {
            left.setPosition(Settings.FLOWER_ROD.POSITION.CLOSE);
            right.setPosition(Settings.FLOWER_ROD.POSITION.CLOSE);
        }
    }

    public void stop() {
        if (!enabled) return;
        // Nothing here yet
    }

    private void debugConnection() {
        String myTag = Settings.FLOWER_ROD.DEBUG.TAG;
        Log.i(myTag, TelemetryPlus.title("DRIVE | CONNECTION"));
        Log.i(myTag, "Front Left: " + (left != null));
        Log.i(myTag, "Front Right: " + (right != null));
        Log.i(myTag, TelemetryPlus.separator());
    }
}
