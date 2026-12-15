package org.firstinspires.ftc.teamcode.Bambusa.Config;

import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotorSimple;

public class ConveyorSettings {
    public HardwareMapSettings  NAMES       = new HardwareMapSettings();
    public DirectionSettings    DIRECTIONS  = new DirectionSettings();
    public SpeedSettings        SPEED       = new SpeedSettings();
    public AutoSettings         AUTO        = new AutoSettings();
    public DebugSettings        DEBUG       = new DebugSettings();

    public static class HardwareMapSettings {
        public String IN    = "intake";
        public String THRU  = "shootM";
        public String OUT   = "shootF";
    }

    public static class DirectionSettings {
        public DcMotorSimple.Direction  IN      = DcMotorSimple.Direction.REVERSE;
        public CRServo.Direction        THRU    = CRServo.Direction.REVERSE;
        public CRServo.Direction        OUT     = CRServo.Direction.REVERSE;
    }

    public static class DebugSettings {
        public String   TAG        = "CONVEYOR";
        public boolean  CONNECTION = true;
        public boolean  POWER      = true;
    }

    public static class SpeedSettings {
        public double IN    = 0.8;
        public double THRU  = 1;
        public double OUT   = 0.085;
    }

    public static class AutoSettings {
        public double FLOWER_DURATION   = 5 * 1000;
        public double TAKEOUT_DELAY     = 1.5 * 1000;
        public double LAUNCH_DURATION   = 4 * 1000;
    }
}
