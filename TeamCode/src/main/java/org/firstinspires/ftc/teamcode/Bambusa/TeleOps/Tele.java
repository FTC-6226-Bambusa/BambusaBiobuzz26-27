package org.firstinspires.ftc.teamcode.Bambusa.TeleOps;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Controls;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Preparation;
import org.firstinspires.ftc.teamcode.Bambusa.Managers.Robot;

// TODO: Set hardware map configuration from | Servo -> CR Servo
// TODO: Fix IMU rotation to prevent weird rotational drifting
// TODO: Add haptic feedback and lights for launcher feedback

@TeleOp(name = "goated teleop", group = "TeleOp")
public class Tele extends OpMode {
    Preparation preparation;
    Controls controls;
    Robot robot;

    @Override
    public void init() {
        // Preparation
        preparation = new Preparation(hardwareMap);
        preparation.init(telemetry);

        // Controls
        controls = new Controls(gamepad1, gamepad2);

        // Robot
        robot = new Robot(hardwareMap);
        robot.init(telemetry);
    }

    @Override
    public void init_loop() {
        preparation.init_loop(controls);
    }

    @Override
    public void loop() {
        preparation.run();
        robot.run(controls);
    }

    @Override
    public void stop() {
        robot.stop();
    }
}