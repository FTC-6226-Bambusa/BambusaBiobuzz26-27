package org.firstinspires.ftc.teamcode.Bambusa.Autos;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.DataLogger;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.RecordedControls;
import org.firstinspires.ftc.teamcode.Bambusa.Managers.Robot;
import org.firstinspires.ftc.teamcode.Bambusa.Procedures.RecordTele;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Preparation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Autonomous(name = "goated playback")
public class PlaybackAuto extends OpMode {
    public int filesBack = 1;

    Preparation preparation;
    RecordedControls controls;
    Robot robot;

    private String loadedFile = null;
    private boolean hasStopped = false;

    @Override
    public void init() {
        // Preparation
        preparation = new Preparation(hardwareMap);
        preparation.init(telemetry);

        // Find all recording files (sorted oldest -> newest)
        List<String> recordings = new ArrayList<>();
        for (String name : DataLogger.getFileNames()) {
            if (name.startsWith(RecordTele.FILE_PREFIX) && name.endsWith(".csv")) {
                recordings.add(name);
            }
        }
        Collections.sort(recordings);

        // Select file going filesBack from the end
        if (!recordings.isEmpty()) {
            int clampedBack = Math.max(1, filesBack);
            int targetIndex = Math.max(0, recordings.size() - clampedBack);
            loadedFile = recordings.get(targetIndex);
            controls = new RecordedControls(loadedFile);
        } else {
            controls = new RecordedControls("");
        }

        // Robot
        robot = new Robot(hardwareMap);
        robot.init(telemetry);

        telemetry.addData("Recordings Found", recordings.size());
        telemetry.addData("Loaded Auto", loadedFile != null ? loadedFile : "NONE");
    }

    @Override
    public void init_loop() {
        preparation.init_loop(controls);
    }

    @Override
    public void start() {
        hasStopped = false;
        controls.start();
    }

    @Override
    public void loop() {
        preparation.run();

        if (!controls.isReplayFinished()) {
            controls.update();
            robot.run(controls);
        } else if (!hasStopped) {
            robot.stop();
            hasStopped = true;
        }

        telemetry.addData("Playing", loadedFile != null ? loadedFile : "NONE");
        telemetry.addData("Status", controls.isReplayFinished() ? "FINISHED" : "RUNNING");
    }

    @Override
    public void stop() {
        if (!hasStopped) {
            robot.stop();
            hasStopped = true;
        }
    }
}