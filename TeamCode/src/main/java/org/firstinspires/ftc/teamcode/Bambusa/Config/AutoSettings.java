package org.firstinspires.ftc.teamcode.Bambusa.Config;

import org.firstinspires.ftc.teamcode.Bambusa.Helpers.PoseConfig;

public class AutoSettings {

    public PoseSettings POSES = new PoseSettings();
    public SubsystemSettings SUBSYSTEMS = new SubsystemSettings();

    public static class PoseSettings {
        public PoseConfig FLOWER = new PoseConfig(83.2759, 9.248, 90);
        public PoseConfig WALL = new PoseConfig(86.4581, 132.5613, 270);
    }

    public static class SubsystemSettings {
        // Takeout
        public double TAKEOUT_MS = 4250;
        public double TAKEOUT_DELAY = 1000;

        // Launching duration
        public double LAUNCHING_DURATION = 4000;

        // Conveyor speeds
        public double IN1_SPEED = 0.5;
        public double IN2_SPEED = 0.18;
    }
}
