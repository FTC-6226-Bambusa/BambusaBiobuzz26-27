package org.firstinspires.ftc.teamcode.Bambusa.Managers;

import com.qualcomm.robotcore.hardware.HardwareMap;
import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Controls;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Conveyor;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Drive;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.FlowerRod;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Launcher;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Pather;

public class Robot {
    public Drive drive;
    public Pather pather;
    public Conveyor conveyor;
    public Launcher launcher;
    public FlowerRod flowerRod;

    public Robot(HardwareMap hardwareMap) {
        drive       = Settings.SYSTEM.useDrive      ? new Drive(hardwareMap)        : new Drive();
        pather      = Settings.SYSTEM.usePather     ? new Pather(hardwareMap)       : new Pather();
        conveyor    = Settings.SYSTEM.useConveyor   ? new Conveyor(hardwareMap)     : new Conveyor();
        launcher    = Settings.SYSTEM.useLauncher   ? new Launcher(hardwareMap)     : new Launcher();
        flowerRod   = Settings.SYSTEM.useFlowerRod  ? new FlowerRod(hardwareMap)    : new FlowerRod();
    }

    public void init(Telemetry telemetry) {
        drive.init(telemetry);
        pather.init(telemetry);
        conveyor.init(telemetry);
        launcher.init(telemetry);
        flowerRod.init(telemetry);
    }

    public void run(Controls controls) {
        drive.run(controls);
        pather.run(controls);
        conveyor.run(controls);
        launcher.run(controls);
        flowerRod.run(controls);
    }

    public void stop() {
        drive.stop();
        pather.stop();
        conveyor.stop();
        launcher.stop();
        flowerRod.stop();
    }
}
