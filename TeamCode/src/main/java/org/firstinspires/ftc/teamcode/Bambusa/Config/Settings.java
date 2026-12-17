package org.firstinspires.ftc.teamcode.Bambusa.Config;

import com.bylazar.configurables.annotations.Configurable;

@Configurable
public class Settings {
    // Constants
    public static SystemSettings        SYSTEM          = new SystemSettings();
    public static GameSettings          GAME            = new GameSettings();
    public static DebugSettings         DEBUG           = new DebugSettings();
    public static LimelightSettings     LIMELIGHT       = new LimelightSettings();
    public static AutoSettings          AUTO            = new AutoSettings();

    // Subsystems
    public static DriveSettings         DRIVE           = new DriveSettings();
    public static LauncherSettings      LAUNCHER        = new LauncherSettings();
    public static PatherSettings        PATHER          = new PatherSettings();
    public static ConveyorSettings      CONVEYOR        = new ConveyorSettings();
    public static FlowerRodSettings     FLOWER_ROD      = new FlowerRodSettings();

    // Experimental
    public static TurretSettings        TURRET          = new TurretSettings();
}