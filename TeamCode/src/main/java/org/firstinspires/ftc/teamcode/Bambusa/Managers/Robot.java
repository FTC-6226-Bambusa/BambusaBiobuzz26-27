package org.firstinspires.ftc.teamcode.Bambusa.Managers;

import com.qualcomm.robotcore.hardware.HardwareMap;
import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Controls;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Conveyor;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Drive;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.FlowerRod;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Pather;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Turret;

public class Robot {
    public Drive        drive;
    public Pather       pather;
    public Conveyor     conveyor;
    public FlowerRod    flowerRod;
    public Turret       turret;

    public Robot(HardwareMap hardwareMap) {
        pather      = Settings.SYSTEM.USE_PATHER        ? new Pather(hardwareMap)       : new Pather();
        drive       = Settings.SYSTEM.USE_DRIVE         ? new Drive(hardwareMap)        : new Drive();
        conveyor    = Settings.SYSTEM.USE_CONVEYOR      ? new Conveyor(hardwareMap)     : new Conveyor();
        flowerRod   = Settings.SYSTEM.USE_FLOWER_ROD    ? new FlowerRod(hardwareMap)    : new FlowerRod();
        turret      = Settings.SYSTEM.USE_TURRET        ? new Turret(hardwareMap)       : new Turret();
    }

    public void init(Telemetry telemetry) {
        pather.init(telemetry);
        drive.init(telemetry);
        conveyor.init(telemetry);
        flowerRod.init(telemetry);
        turret.init(telemetry);
    }

    public void run(Controls controls) {
        pather.run(controls);
        drive.run(controls);
        conveyor.run(controls);
        flowerRod.run(controls);
        turret.run(controls);
    }

    public void stop() {
        pather.stop();
        drive.stop();
        conveyor.stop();
        flowerRod.stop();
        turret.stop();
    }
}
