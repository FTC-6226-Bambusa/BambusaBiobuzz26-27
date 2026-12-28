package org.firstinspires.ftc.teamcode.Bambusa.Config;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Templates.TagClusterConfig;

public class AprilTagSettings {
    public IDSettings       IDS         = new IDSettings();
    public PositionSettings POSITIONS   = new PositionSettings();
    public TipSettings      TIP_WINDOW  = new TipSettings();

    // Size of each April Tag
    public double SIZE = 3.25;

    public static class PositionSettings {
        public double FL = -6.5;
        public double CL = -2.75;
        public double CR = 2.75;
        public double FR = 6.5;
    }

    public static class TipSettings {
        public double minPitch = 10;
        public double maxPitch = 80;
    }

    public static class IDSettings {
        public TagClusterConfig BLUE_DOWN = new TagClusterConfig(38, 39, 40, 41);
        public TagClusterConfig BLUE_UP   = new TagClusterConfig(42, 43, 44, 45);
        public TagClusterConfig RED_DOWN  = new TagClusterConfig(30, 31, 32, 33);
        public TagClusterConfig RED_UP    = new TagClusterConfig(34, 35, 36, 37);
    }
}