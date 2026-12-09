package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.pedro.Constants;

// TODO: Grounding DINO

public class Pather {
    private Follower follower;
    private Pose holdPose;
    public static Pose storedPose;
    private boolean enabled = true;

    public Pather(HardwareMap hardwareMap) {
        follower = Constants.create(hardwareMap);
    }

    public Pather(Follower follower) {
        this.follower = follower;
    }

    // Null case
    public Pather() {
        enabled = false;
    }

    // OpMode methods
    public void init(Telemetry telemetry) {
        if (!enabled) return;

        follower.setPose(storedPose);
        holdPose = null;

        // Debugging localization
        if (Settings.DEBUG.LOCALIZATION.logRobotPosition) debugLocalization(telemetry);
    }

    public void run(Controls controls) {
        if (!enabled) return;
        follower.stop();

        // Holds the current position
        if (controls.holdPosition()) {
            if (holdPose == null) holdPose = follower.pose();
            follower.hold(holdPose);
        }  else {
            holdPose = null;
        }

        // Moves to an aiming position
        if (controls.moveToAim()) {
            follower.hold(Settings.PATHER.POSES.SHOOT_POSE.toPose());
        }

        follower.update();
    }

    public void stop() {
        if (!enabled) return;
        follower.stop();
        follower.update();
        storedPose = follower.pose();
    }

    // Utilities
    public void resetStoredPose() {
        switch (Settings.GAME.alliance) {
            case RED:   storedPose = Settings.AUTO.POSES.RED.toPose(); break;
            case BLUE:  storedPose = Settings.AUTO.POSES.BLUE.toPose(); break;
            default:    enabled = false;
        }
    }

    // Debugging
    public void debugLocalization(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("PATHER"), "").setRetained(true);
        telemetry.addData("X: ", () -> follower.pose().x());
        telemetry.addData("Y: ", () -> follower.pose().y());
        telemetry.addData("H: ", () -> follower.pose().heading());
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }
}
