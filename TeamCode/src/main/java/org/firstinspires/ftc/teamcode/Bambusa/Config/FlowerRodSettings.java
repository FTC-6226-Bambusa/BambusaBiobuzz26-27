package org.firstinspires.ftc.teamcode.Bambusa.Config;

public class FlowerRodSettings {
    public HardwareMapSettings  NAMES       = new HardwareMapSettings();
    public PositionSettings     POSITION    = new PositionSettings();
    public DebugSettings        DEBUG       = new DebugSettings();


    public static class HardwareMapSettings {
        public String left = "left";
        public String right = "right";
    }

    public static class DebugSettings {
        public String TAG = "FLOWER ROD";
        public boolean CONNECTION = true;
        public boolean POSITION = true;
    }

    public static class PositionSettings {
        public double OPEN = 140;
        public double CLOSE = 0;
    }
}
