package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import com.qualcomm.robotcore.hardware.Gamepad;

public class Controls {
    public Gamepad g1, g2;

    public Controls(Gamepad g1, Gamepad g2) {
        this.g1 = g1;
        this.g2 = g2;
    }

    // Driving
    public double forward() {
        return -g1.left_stick_y;
    }

    public double strafe() {
        return g1.left_stick_x;
    }

    public double turn() {
        return g1.right_stick_x;
    }

    public double boost() {
        return g1.left_trigger;
    }

    public boolean resetYaw() {
        // Resets field centric driving forward direction
        return g1.dpad_down || g1.dpad_up || g1.dpad_left || g1.dpad_right;
    }

    // Pather
    public boolean holdPosition() {
        return g1.b;
    }

    public boolean moveToAim() {
        return g1.right_trigger_pressed;
    }

    // Conveyor
    public boolean takeout() {
        return g2.left_bumper;
    }

    public boolean reverse() {
        return g2.y;
    }

    public boolean intake() {
        return g2.left_trigger_pressed;
    }

    // Launcher
    public boolean shoot() {
        return g2.right_trigger_pressed;
    }

    // Flower rod
    public boolean rodUp() {
        return g2.dpad_up;
    }

    public boolean rodDown() {
        return g2.dpad_down;
    }

    // Preparation
    public boolean switchAlliance() {
        return g1.aWasPressed() || g2.aWasPressed();
    }

    public boolean switchPosition() {
        // Nothing here yet
        return g1.yWasPressed() || g2.yWasPressed();
    }

    // Testing
    public boolean nothing() {
        return false;
    }
}
