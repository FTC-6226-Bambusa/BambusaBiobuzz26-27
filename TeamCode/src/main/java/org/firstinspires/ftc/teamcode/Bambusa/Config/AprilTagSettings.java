package org.firstinspires.ftc.teamcode.Bambusa.Config;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Templates.TagClusterConfig;

public class AprilTagSettings {
    public IDSettings       IDS         = new IDSettings();
    public PositionSettings POSITIONS   = new PositionSettings();
    public TipSettings      TIP_WINDOW  = new TipSettings();

    // Size of each April Tag
    public double SIZE = 3.25;

    public static class PositionSettings {
        public double A1 = -6.5;
        public double A2 = -2.75;
        public double A3 = 2.75;
        public double A4 = 6.5;
    }

    public static class TipSettings {
        public double MIN_PITCH = 10;
        public double MAX_PITCH = 80;
    }

    public static class IDSettings {
        public TagClusterConfig BLUE_DOWN = new TagClusterConfig(38, 39, 40, 41);
        public TagClusterConfig BLUE_UP   = new TagClusterConfig(42, 43, 44, 45);
        public TagClusterConfig RED_DOWN  = new TagClusterConfig(30, 31, 32, 33);
        public TagClusterConfig RED_UP    = new TagClusterConfig(34, 35, 36, 37);
    }
}