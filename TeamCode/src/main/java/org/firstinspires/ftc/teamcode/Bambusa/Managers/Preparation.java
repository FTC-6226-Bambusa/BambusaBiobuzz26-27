package org.firstinspires.ftc.teamcode.Bambusa.Managers;

import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.TelemetryPlus;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Controls;

import java.util.List;

public class Preparation {
    private final List<LynxModule> hubs;

    public Preparation(HardwareMap hardwareMap) {
        hubs = hardwareMap.getAll(LynxModule.class);
    }

    public void init(Telemetry telemetry) {
        // Enable manual bulk caching
        for (LynxModule hub : hubs) {
            hub.setBulkCachingMode(
                    Settings.SYSTEM.USE_MANUAL_BULK_CACHING
                    ? LynxModule.BulkCachingMode.MANUAL
                    : LynxModule.BulkCachingMode.AUTO
            );
        }

        // Displaying alliance/position selections
        showAllianceSelection(telemetry);
        showPositionSelection(telemetry);
    }

    public void init_loop(Controls controls) {
        // Switching alliance
        if (controls.switchAlliance()) Settings.GAME.ALLIANCE = Settings.GAME.ALLIANCE.toggle();
        if (controls.switchPosition()) Settings.GAME.POSITION = Settings.GAME.POSITION.toggle();
    }

    public void run() {
        // Read hub snapshots in bulk if enabled
        if (Settings.SYSTEM.USE_MANUAL_BULK_CACHING)
            for (LynxModule hub : hubs) hub.clearBulkCache();
    }

    private void showAllianceSelection(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("ALLIANCE SELECTION"), "").setRetained(true);
        telemetry.addData("Alliance Selected: ", () -> Settings.GAME.ALLIANCE.toString());
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }

    private void showPositionSelection(Telemetry telemetry) {
        telemetry.addData(TelemetryPlus.title("POSITION SELECTION"), "").setRetained(true);
        telemetry.addData("Position Selected: ", () -> Settings.GAME.POSITION.toString());
        telemetry.addData(TelemetryPlus.separator(), "").setRetained(true);
    }
}
