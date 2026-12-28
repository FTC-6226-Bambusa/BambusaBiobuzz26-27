package org.firstinspires.ftc.teamcode.Bambusa.Config;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Templates.PoseConfig;

public class AutoSettings {

    public PoseSettings POSES = new PoseSettings();

    public static class PoseSettings {
        public PoseConfig FLOWER = new PoseConfig(83.2759, 9.248, 90);
        public PoseConfig WALL = new PoseConfig(86.4581, 132.5613, 270);
    }

    public static class OpponentSettings {
        public double OPPONENT_DELAY = 5 * 1000;
    }
}
