package org.firstinspires.ftc.teamcode.Bambusa.Procedures;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.RecordedControls;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Preparation;
import org.firstinspires.ftc.teamcode.Bambusa.Managers.Robot;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

@TeleOp(name = "goated recorder", group = "Procedures")
public class RecordTele extends OpMode {
    public static final String FILE_PREFIX = "rec_";

    Preparation preparation;
    RecordedControls controls;
    Robot robot;

    private String fileName;

    @Override
    public void init() {
        // Preparation
        preparation = new Preparation(hardwareMap);
        preparation.init(telemetry);

        // Controls (Record mode)
        controls = new RecordedControls(gamepad1, gamepad2);

        // Create timestamped filename
        String timestamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        fileName = FILE_PREFIX + timestamp + ".csv";

        // Robot
        robot = new Robot(hardwareMap);
        robot.init(telemetry);

        telemetry.addData("Recording Target", fileName);
    }

    @Override
    public void init_loop() {
        preparation.init_loop(controls);
    }

    @Override
    public void start() {
        controls.start();
    }

    @Override
    public void loop() {
        // Records snapshot
        controls.update();

        preparation.run();
        robot.run(controls);

        telemetry.addData("Recording", fileName);
        telemetry.addData("Frames", controls.getFrameCount());
    }

    @Override
    public void stop() {
        // Saving recording
        if (controls.getFrameCount() > 0) {
            boolean saved = controls.save(fileName);
            telemetry.addData("Saved", saved ? fileName : "FAILED");
        }

        robot.stop();
    }
}