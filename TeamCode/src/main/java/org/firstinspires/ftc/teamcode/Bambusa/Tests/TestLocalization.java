package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import com.pedropathing.math.Pose;
import com.pedropathing.revhub.localizers.ThreeWheelLocalizer;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Controls;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Drive;
import org.firstinspires.ftc.teamcode.pedro.Constants;

@TeleOp(name = "Test Localization", group = "Testing")
public class TestLocalization extends OpMode {
    public Controls controls;
    public Drive drive;
    public ThreeWheelLocalizer localizer;

    @Override
    public void init() {
        // Controls
        controls = new Controls(gamepad1, gamepad2);

        // Drive
        drive = new Drive(hardwareMap);
        drive.init(telemetry);

        // Localizer
        localizer = new ThreeWheelLocalizer(hardwareMap, Constants.localizerConfig);
        localizer.setPose(new Pose(0, 0, 0));

        // Debugs
        telemetry.addData(TelemetryPlus.title("LOCALIZER POSITION"), "").setRetained(true);
        telemetry.addData("x",          () -> Math.round(localizer.pose().x()));
        telemetry.addData("y",          () -> Math.round(localizer.pose().y()));
        telemetry.addData("heading",    () -> Math.round(localizer.pose().heading() * 100) / 100);
    }

    @Override
    public void loop() {
        // Updating localizer
        localizer.update();

        // Running drive
        drive.run(controls);
    }
}
