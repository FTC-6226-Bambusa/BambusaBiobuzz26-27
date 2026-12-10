package org.firstinspires.ftc.teamcode.Bambusa.Config;

import com.pedropathing.revhub.localizers.Encoder;
import com.qualcomm.hardware.rev.RevHubOrientationOnRobot;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.PoseConfig;

public class PatherSettings {
    public HardwareMapSettings  NAMES       = new HardwareMapSettings();
    public DirectionSettings    DIRECTIONS  = new DirectionSettings();
    public PositionSettings     POSITIONS   = new PositionSettings();
    public PoseSettings         POSES       = new PoseSettings();
    public DebugSettings        DEBUG       = new DebugSettings();

    public static class HardwareMapSettings {
        public String LEFT   = Settings.DRIVE.NAMES.FL;
        public String RIGHT  = Settings.DRIVE.NAMES.BR;
        public String STRAFE = Settings.DRIVE.NAMES.BL;
    }

    public static class PositionSettings {
        public double LEFT      = 7.225;
        public double RIGHT     = -7.225;
        public double STRAFE    = -3.575;
    }

    public static class DebugSettings {
        public String TAG = "PATHER";
        public boolean POSITION = true;
    }

    public static class DirectionSettings {
        public double LEFT   = Encoder.FORWARD;
        public double RIGHT  = Encoder.FORWARD;
        public double STRAFE = Encoder.REVERSE;

        public RevHubOrientationOnRobot IMU = new RevHubOrientationOnRobot(
                RevHubOrientationOnRobot.LogoFacingDirection.LEFT,
                RevHubOrientationOnRobot.UsbFacingDirection.UP
        );
    }

    public static class PoseSettings {
        public PoseConfig SHOOT_POSE = new PoseConfig(5, 5, 4);
    }
}