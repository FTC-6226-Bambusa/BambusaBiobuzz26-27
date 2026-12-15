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
        pather      = Settings.SYSTEM.USE_PATHER        ? new Pather(hardwareMap)       : new Pather();
        drive       = Settings.SYSTEM.USE_DRIVE         ? new Drive(hardwareMap)        : new Drive();
        conveyor    = Settings.SYSTEM.USE_CONVEYOR      ? new Conveyor(hardwareMap)     : new Conveyor();
        launcher    = Settings.SYSTEM.USE_LAUNCHER      ? new Launcher(hardwareMap)     : new Launcher();
        flowerRod   = Settings.SYSTEM.USE_FLOWER_ROD    ? new FlowerRod(hardwareMap)    : new FlowerRod();
    }

    public void init(Telemetry telemetry) {
        pather.init(telemetry);
        drive.init(telemetry);
        conveyor.init(telemetry);
        launcher.init(telemetry);
        flowerRod.init(telemetry);
    }

    public void run(Controls controls) {
        pather.run(controls);
        drive.run(controls);
        conveyor.run(controls);
        launcher.run(controls);
        flowerRod.run(controls);
    }

    public void stop() {
        pather.stop();
        drive.stop();
        conveyor.stop();
        launcher.stop();
        flowerRod.stop();
    }
}
