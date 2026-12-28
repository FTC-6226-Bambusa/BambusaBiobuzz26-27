package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotorEx;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.PIDF;

@TeleOp(name = "Test Turret TPR", group = "Test")
public class TestTurretTPR extends OpMode {
    private DcMotorEx aim;
    private PIDF aimPIDF;

    private double startTicks = 0;
    private double targetAngleRad = 0;

    // Edge-detection flags so each button press triggers only once
    private boolean prevDpadRight = false;
    private boolean prevDpadLeft = false;
    private boolean prevDpadUp = false;
    private boolean prevDpadDown = false;
    private boolean prevA = false;

    @Override
    public void init() {
        aim = hardwareMap.get(DcMotorEx.class, Settings.TURRET.NAMES.AIM);
        aim.setDirection(Settings.TURRET.DIRECTIONS.AIM);
        aimPIDF = new PIDF(aim, Settings.TURRET.PIDF.AIM);

        startTicks = aim.getCurrentPosition();
        targetAngleRad = 0;
    }

    @Override
    public void loop() {
        // +90 deg / -90 deg steps
        if (gamepad1.dpad_right && !prevDpadRight) {
            targetAngleRad += Math.PI / 2.0;
        }
        if (gamepad1.dpad_left && !prevDpadLeft) {
            targetAngleRad -= Math.PI / 2.0;
        }

        // +15 deg / -15 deg fine steps
        if (gamepad1.dpad_up && !prevDpadUp) {
            targetAngleRad += Math.toRadians(15.0);
        }
        if (gamepad1.dpad_down && !prevDpadDown) {
            targetAngleRad -= Math.toRadians(15.0);
        }

        // Return to starting 0 deg angle
        if (gamepad1.a && !prevA) {
            targetAngleRad = 0.0;
        }

        prevDpadRight = gamepad1.dpad_right;
        prevDpadLeft = gamepad1.dpad_left;
        prevDpadUp = gamepad1.dpad_up;
        prevDpadDown = gamepad1.dpad_down;
        prevA = gamepad1.a;

        // Ticks Per Radian (TPR): ticks = radians * TPR
        double targetTicks = startTicks + (targetAngleRad * Settings.TURRET.PIDF.TPR);
        aimPIDF.setPosition(targetTicks);

        double currentTicks = aim.getCurrentPosition();
        double deltaTicks = currentTicks - startTicks;

        telemetry.addLine("Controls: D-Pad L/R = -/+90 deg | U/D = +/-15 deg | A = 0 deg");
        telemetry.addData("Configured TPR (ticks/rad)", Settings.TURRET.PIDF.TPR);
        telemetry.addData("Target Angle (deg)", "%.1f", Math.toDegrees(targetAngleRad));
        telemetry.addData("Target Angle (rad)", "%.3f", targetAngleRad);
        telemetry.addData("Target Ticks", "%.1f", targetTicks);
        telemetry.addData("Current Ticks", "%.1f", currentTicks);
        telemetry.addData("Ticks Moved", "%.1f", deltaTicks);
        telemetry.update();
    }
}