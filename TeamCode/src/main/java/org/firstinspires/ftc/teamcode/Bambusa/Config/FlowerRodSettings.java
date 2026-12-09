package org.firstinspires.ftc.teamcode.Bambusa.Config;

import com.qualcomm.robotcore.hardware.Servo;

public class FlowerRodSettings {
    public HardwareMapSettings  NAMES       = new HardwareMapSettings();
    public PositionSettings     POSITION    = new PositionSettings();

    public static class HardwareMapSettings {
        public String left = "left";
        public String right = "right";
    }

    public static class PositionSettings {
        public double OPEN = 140;
        public double CLOSE = 0;
    }
}
