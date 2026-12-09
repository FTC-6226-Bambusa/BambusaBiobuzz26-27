package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class TelemetryPlus {
    // Returns a separator
    public static String separator() {
        return Settings.DEBUG.STYLE.separatorChar.repeat(
                Settings.DEBUG.STYLE.separatorLength
        );
    }

    // Returns separator with a title at the center
    public static String title(String title) {
        String ch = Settings.DEBUG.STYLE.separatorChar;
        return ch.repeat(2) + " " + title + " " + ch.repeat(Settings.DEBUG.STYLE.separatorLength - title.length() - 4);
    }
}
