package org.firstinspires.ftc.teamcode.Bambusa.Config;

import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.Servo;

public class ConveyorSettings {
    public HardwareMapSettings  NAMES       = new HardwareMapSettings();
    public DirectionSettings    DIRECTIONS  = new DirectionSettings();
    public SpeedSettings        SPEED       = new SpeedSettings();
    public DebugSettings        DEBUG       = new DebugSettings();

    public static class HardwareMapSettings {
        public String in1 = "intake";
        public String in2 = "shootM";
        public String out = "shootF";
    }

    public static class DirectionSettings {
        public DcMotorSimple.Direction in1 = DcMotorSimple.Direction.REVERSE;
        public Servo.Direction in2 = Servo.Direction.REVERSE;
        public Servo.Direction out = Servo.Direction.REVERSE;
    }

    public static class DebugSettings {
        public String TAG = "CONVEYOR";
        public boolean CONNECTION = true;
    }

    public static class SpeedSettings {
        public double in1 = 0.5;
        public double in2 = 1;
        public double out = 1;
    }
}
