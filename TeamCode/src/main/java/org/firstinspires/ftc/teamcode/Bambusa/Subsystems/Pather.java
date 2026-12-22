package org.firstinspires.ftc.teamcode.Bambusa.Subsystems;

import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.pedro.Constants;

public class Pather {
    private Follower follower;
    private boolean enabled = true;

    private Pose holdPose = null;
    public static Pose storedPose = null;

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

        // Setting pose to existing pose or starting pose
        if (storedPose == null) {
            switch (Settings.GAME.POSITION) {
                case FLOWER:    storedPose = Settings.AUTO.POSES.FLOWER.toPose(); break;
                case WALL:      storedPose = Settings.AUTO.POSES.WALL.toPose(); break;
                default:        enabled = false; return;
            }
        }

        follower.setPose(storedPose);

        // Debugging localization
        if (Settings.PATHER.DEBUG.POSITION) debugLocalization(telemetry);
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
    public void setPose(Pose pose) {
        follower.setPose(pose);
    }

    // Debugging
    public void debugLocalization(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("PATHER | LOCALIZATION"), "").setRetained(true);
        telemetry.addData("X: ", () -> follower.pose().x());
        telemetry.addData("Y: ", () -> follower.pose().y());
        telemetry.addData("H: ", () -> follower.pose().heading());
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }

    // Getters
    public Pose pose() {
        return follower.pose();
    }

    public boolean isEnabled() {
        return enabled;
    }
}
