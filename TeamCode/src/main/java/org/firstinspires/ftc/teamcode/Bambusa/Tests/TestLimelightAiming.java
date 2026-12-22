package org.firstinspires.ftc.teamcode.Bambusa.Tests;

import com.qualcomm.hardware.limelightvision.LLResult;
import com.qualcomm.hardware.limelightvision.LLResultTypes;
import com.qualcomm.hardware.limelightvision.Limelight3A;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Helpers.PIDF;

import java.util.List;

@TeleOp(name = "Test Limelight Aiming", group = "Test")
public class TestLimelightAiming extends OpMode {
    private static final double DEADBAND_DEG = 0.75;

    // Flip to -1.0 if increasing encoder ticks moves the tag further away (increases tx)
    private static final double TX_SIGN = -1.0;

    // If Settings.TURRET.PIDF.TPR is motor TPR (not turret TPR), multiply by your gear ratio here
    private static final double TICKS_PER_TURRET_REV = Settings.TURRET.PIDF.TPR;

    // Typical Limelight capture + pipeline latency (tune between 30–60 ms if it still overshoots)
    private static final double CAMERA_LATENCY_MS = 45.0;

    // Smoothing factor (0.0–1.0) to filter AprilTag jitter; 1.0 = no smoothing
    private static final double SMOOTHING = 0.1;

    // How long to keep trying to track the same tag ID before switching
    private static final double TAG_LOCK_TIMEOUT_MS = 250.0;

    private static final int HISTORY_SIZE = 64;

    private Limelight3A ll3a;
    private DcMotorEx aim;
    private PIDF aimPIDF;

    private final ElapsedTime timer = new ElapsedTime();
    private final double[] timeHistory = new double[HISTORY_SIZE];
    private final double[] tickHistory = new double[HISTORY_SIZE];
    private int historyHead = 0;
    private int historyCount = 0;

    private double targetTicks = 0;
    private double lastTxDeg = Double.NaN;
    private int lockedTagId = -1;
    private double lastTagSeenMs = 0;

    @Override
    public void init() {
        aim = hardwareMap.get(DcMotorEx.class, Settings.TURRET.NAMES.AIM);
        aim.setDirection(Settings.TURRET.DIRECTIONS.AIM);
        aimPIDF = new PIDF(aim, Settings.TURRET.PIDF.AIM);

        targetTicks = aim.getCurrentPosition();

        ll3a = hardwareMap.get(Limelight3A.class, Settings.TURRET.NAMES.CAM);
        ll3a.pipelineSwitch(0);
        ll3a.start();
    }

    @Override
    public void start() {
        timer.reset();
        historyHead = 0;
        historyCount = 0;
        lastTxDeg = Double.NaN;
        lockedTagId = -1;
        targetTicks = aim.getCurrentPosition();
    }

    @Override
    public void loop() {
        double nowMs = timer.milliseconds();
        double currentTicks = aim.getCurrentPosition();
        recordHistory(nowMs, currentTicks);

        LLResult result = ll3a.getLatestResult();
        LLResultTypes.FiducialResult bestTag = selectTag(result, nowMs);

        if (bestTag != null) {
            double txDeg = bestTag.getTargetXDegrees();

            // Only update target when a new Limelight frame arrives
            if (txDeg != lastTxDeg) {
                lastTxDeg = txDeg;

                if (Math.abs(txDeg) > DEADBAND_DEG) {
                    double ticksAtCapture = getTicksAtTime(nowMs - CAMERA_LATENCY_MS);
                    double errorTicks = TX_SIGN * (txDeg / 360.0) * TICKS_PER_TURRET_REV;
                    double desiredTarget = ticksAtCapture + errorTicks;
                    targetTicks += SMOOTHING * (desiredTarget - targetTicks);
                }
            }

            telemetry.addData("Tag ID", bestTag.getFiducialId());
            telemetry.addData("tx (deg)", "%.2f", txDeg);
        } else {
            lastTxDeg = Double.NaN;
            if (nowMs - lastTagSeenMs > TAG_LOCK_TIMEOUT_MS) {
                lockedTagId = -1;
            }
            telemetry.addLine("No AprilTag detected - holding position");
        }

        // Always update the PIDF controller every loop so it holds targetTicks cleanly
        aimPIDF.setPosition(targetTicks);

        telemetry.addData("Aim Current Ticks", "%.1f", currentTicks);
        telemetry.addData("Aim Target Ticks", "%.1f", targetTicks);
        telemetry.update();
    }

    private LLResultTypes.FiducialResult selectTag(LLResult result, double nowMs) {
        if (result == null || !result.isValid()) {
            return null;
        }
        List<LLResultTypes.FiducialResult> fiducials = result.getFiducialResults();
        if (fiducials == null || fiducials.isEmpty()) {
            return null;
        }

        LLResultTypes.FiducialResult lockedMatch = null;
        LLResultTypes.FiducialResult largestTag = null;
        for (LLResultTypes.FiducialResult f : fiducials) {
            if (f.getFiducialId() == lockedTagId) {
                lockedMatch = f;
            }
            if (largestTag == null || f.getTargetArea() > largestTag.getTargetArea()) {
                largestTag = f;
            }
        }

        LLResultTypes.FiducialResult chosen = (lockedMatch != null) ? lockedMatch : largestTag;
        if (chosen != null) {
            lockedTagId = chosen.getFiducialId();
            lastTagSeenMs = nowMs;
        }
        return chosen;
    }

    private void recordHistory(double timeMs, double ticks) {
        timeHistory[historyHead] = timeMs;
        tickHistory[historyHead] = ticks;
        historyHead = (historyHead + 1) % HISTORY_SIZE;
        if (historyCount < HISTORY_SIZE) {
            historyCount++;
        }
    }

    private double getTicksAtTime(double targetTimeMs) {
        if (historyCount == 0) {
            return aim.getCurrentPosition();
        }
        double bestTicks = aim.getCurrentPosition();
        double bestDiff = Double.MAX_VALUE;
        for (int i = 0; i < historyCount; i++) {
            int idx = (historyHead - 1 - i + HISTORY_SIZE) % HISTORY_SIZE;
            double diff = Math.abs(timeHistory[idx] - targetTimeMs);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestTicks = tickHistory[idx];
            }
        }
        return bestTicks;
    }

    @Override
    public void stop() {
        if (ll3a != null) {
            ll3a.stop();
        }
    }
}