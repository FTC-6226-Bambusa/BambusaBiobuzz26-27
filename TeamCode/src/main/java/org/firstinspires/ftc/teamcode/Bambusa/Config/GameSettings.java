package org.firstinspires.ftc.teamcode.Bambusa.Config;

public class GameSettings {
    // Alliance
    public ALLIANCES ALLIANCE = ALLIANCES.BLUE;
    public enum ALLIANCES {
        BLUE, RED;

        // Utility
        public ALLIANCES toggle() {
            return (this == RED) ? BLUE : RED;
        }
    }

    // Starting position
    public FIELD_POSITION POSITION = FIELD_POSITION.FLOWER;
    public enum FIELD_POSITION {
        FLOWER, WALL;

        // Utility
        public FIELD_POSITION toggle() {
            return (this == WALL) ? FLOWER : WALL;
        }
    }

    // April tags
    public AprilTagSettings APRIL_TAGS = new AprilTagSettings();
}
