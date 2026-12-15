package org.firstinspires.ftc.teamcode.Bambusa.Config;

import com.qualcomm.robotcore.hardware.DcMotorSimple;

public class LauncherSettings {
    public HardwareMapSettings  NAMES       = new HardwareMapSettings();
    public DirectionSettings    DIRECTIONS  = new DirectionSettings();
    public SpeedSettings        SPEED       = new SpeedSettings();
    public PIDFSettings         PIDF        = new PIDFSettings();
    public DebugSettings        DEBUG      = new DebugSettings();

    public static class HardwareMapSettings {
        public String LEFT_MOTOR = "shootL";
        public String RIGHT_MOTOR = "shootR";
    }

    public static class DirectionSettings {
        public DcMotorSimple.Direction LEFT_MOTOR = DcMotorSimple.Direction.FORWARD;
        public DcMotorSimple.Direction RIGHT_MOTOR = DcMotorSimple.Direction.REVERSE;
    }

    public static class DebugSettings {
        public String TAG = "LAUNCHER";
        public boolean CONNECTION = true;
        public boolean POWER = true;
        public boolean VELOCITY = true;
    }

    public static class PIDFSettings {
        public double p = 0;
        public double i = 0;
        public double d = 0;
        public double f = 0.00036;
        public double voltageAdaption = 0.0000001;
        public double idealVoltage = 13.7;
    }

    public static class SpeedSettings {
        public double NORMAL = 1025;
    }
}
