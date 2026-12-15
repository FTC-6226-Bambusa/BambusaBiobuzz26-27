package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class TelemetryPlus {
    // Returns a separator
    public static String separator() {
        return Settings.DEBUG.CHAR.repeat(
                Math.max(0, Settings.DEBUG.LINE_LENGTH)
        );
    }

    // Returns separator with a title at the center
    public static String title(String title) {
        String ch = Settings.DEBUG.CHAR;
        int trailingCount = Math.max(0, Settings.DEBUG.LINE_LENGTH - title.length() - 4);
        return ch.repeat(2) + " " + title + " " + ch.repeat(trailingCount);
    }
}