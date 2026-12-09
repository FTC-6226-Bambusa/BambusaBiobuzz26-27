package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class FlowerRod {
    private Servo left, right;

    private boolean enabled = true;

    public FlowerRod(HardwareMap hardwareMap) {
        left = hardwareMap.tryGet(Servo.class, Settings.ROD.NAMES.left);
        right = hardwareMap.tryGet(Servo.class, Settings.ROD.NAMES.right);
    }

    public FlowerRod() {
        enabled = false;
    }

    // OpMode methods
    public void init(Telemetry telemetry) {
        if (!enabled) return;
        enabled = left == null || right == null;
    }

    public void run(Controls controls) {
        if (!enabled) return;

        // Opening and closing
        if (controls.flower()) {
            left.setPosition(Settings.ROD.POSITION.OPEN);
            right.setPosition(Settings.ROD.POSITION.OPEN);
        } else {
            left.setPosition(Settings.ROD.POSITION.CLOSE);
            right.setPosition(Settings.ROD.POSITION.CLOSE);
        }
    }

    public void stop() {
        if (!enabled) return;
    }
}
