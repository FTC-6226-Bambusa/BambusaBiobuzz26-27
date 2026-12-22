package org.firstinspires.ftc.teamcode.Bambusa.Config;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.HiveTagCluster;

public class AprilTagSettings {
    // IDs
    public HiveTagCluster BLUE_DOWN = new HiveTagCluster(38, 39, 40, 41);
    public HiveTagCluster BLUE_UP   = new HiveTagCluster(42, 43, 44, 45);
    public HiveTagCluster RED_DOWN  = new HiveTagCluster(30, 31, 32, 33);
    public HiveTagCluster RED_UP    = new HiveTagCluster(34, 35, 36, 37);

    // Position and size
    public PositionSettings POSITIONS = new PositionSettings();
    public double SIZE = 3.25;

    // Tipping
    public TipSettings TIP_WINDOW = new TipSettings();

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
}