package org.firstinspires.ftc.teamcode.Bambusa.Config;

import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.PIDFCoefficients;

public class TurretSettings {
    public HardwareMapSettings  NAMES       = new HardwareMapSettings();
    public DirectionSettings    DIRECTIONS  = new DirectionSettings();
    public SpeedSettings        SPEED       = new SpeedSettings();
    public DebugSettings        DEBUG       = new DebugSettings();
    public PIDFSettings         PIDF        = new PIDFSettings();

    public static class HardwareMapSettings {
        public String CAM       = "lemonlight";
        public String AIM       = "aim";
        public String LAUNCH    = "launch";
    }

    public static class DirectionSettings {
        public DcMotorSimple.Direction AIM      = DcMotorSimple.Direction.FORWARD;
        public DcMotorSimple.Direction LAUNCH   = DcMotorSimple.Direction.FORWARD;
    }

    public static class DebugSettings {
        public String TAG = "TURRET";
        public boolean CONNECTION       = true;
        public boolean LAUNCH_VELOCITY  = true;
        public boolean AIM_POSITION     = true;
    }

    public static class PIDFSettings {
        public double TPR = 168.29;

        // F is static friction
        public PIDFCoefficients AIM     = new PIDFCoefficients(0.004, 0, 0.001, 0);
        public PIDFCoefficients LAUNCH  = new PIDFCoefficients(0, 0, 0, 0);
    }

    public static class SpeedSettings {
        public double LAUNCH_SPEED = 1;
    }
}
