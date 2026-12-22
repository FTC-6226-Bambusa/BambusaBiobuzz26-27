package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import org.firstinspires.ftc.robotcore.external.navigation.Pose3D;
import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;

import com.qualcomm.hardware.limelightvision.LLResult;
import com.qualcomm.hardware.limelightvision.LLResultTypes;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose3D;

import java.util.List;

// TODO: Ensure that the limelight has the correct positions set on the web interface
public class HiveTagCluster {
    public double fl, cl, cr, fr;

    public HiveTagCluster(double fl, double fr, double cl, double cr) {
        this.fl = fl;
        this.cl = cl;
        this.cr = cr;
        this.fr = fr;
    }

    public Pose3D getHiveCenter(Pose3D flPose, Pose3D clPose, Pose3D crPose, Pose3D frPose) {
        Pose3DPlus centerFl = (flPose != null) ? Pose3DPlus.translateLocal(flPose, -Settings.GAME.APRIL_TAGS.POSITIONS.FL, 0, 0) : null;
        Pose3DPlus centerCl = (clPose != null) ? Pose3DPlus.translateLocal(clPose, -Settings.GAME.APRIL_TAGS.POSITIONS.CL, 0, 0) : null;
        Pose3DPlus centerCr = (crPose != null) ? Pose3DPlus.translateLocal(crPose, -Settings.GAME.APRIL_TAGS.POSITIONS.CR, 0, 0) : null;
        Pose3DPlus centerFr = (frPose != null) ? Pose3DPlus.translateLocal(frPose, -Settings.GAME.APRIL_TAGS.POSITIONS.FR, 0, 0) : null;
        return Pose3DPlus.average(centerFl, centerCl, centerCr, centerFr);
    }

    public Pose3D pollHive(List<LLResultTypes.FiducialResult> fiducials) {
        if (fiducials == null || fiducials.isEmpty()) {
            return null;
        }

        Pose3D flPose = null;
        Pose3D clPose = null;
        Pose3D crPose = null;
        Pose3D frPose = null;
        boolean foundTippedTag = false;

        for (LLResultTypes.FiducialResult fiducial : fiducials) {
            if (fiducial == null) continue;

            int id = fiducial.getFiducialId();
            if (!ownsTag(id)) continue;

            Pose3D pose = fiducial.getTargetPoseRobotSpace();
            if (!isValidPose(pose) || !isFacingUp(pose)) continue;

            foundTippedTag = true;
            if (id == (int) fl) {
                flPose = pose;
            } else if (id == (int) cl) {
                clPose = pose;
            } else if (id == (int) cr) {
                crPose = pose;
            } else if (id == (int) fr) {
                frPose = pose;
            }
        }

        if (!foundTippedTag) {
            return null;
        }
        return getHiveCenter(flPose, clPose, crPose, frPose);
    }

    public boolean ownsTag(int id) {
        return id == (int) fl || id == (int) cl || id == (int) cr || id == (int) fr;
    }

    public boolean isFacingUp(Pose3D tagPose) {
        double pitch = tagPose.getOrientation().getPitch(AngleUnit.DEGREES);
        return Settings.GAME.APRIL_TAGS.TIP_WINDOW.minPitch <= pitch && pitch <= Settings.GAME.APRIL_TAGS.TIP_WINDOW.maxPitch;
    }

    private static boolean isValidPose(Pose3D pose) {
        if (pose == null) return false;
        return pose.getPosition().x != 0 ||
               pose.getPosition().y != 0 ||
               pose.getPosition().z != 0;
    }
}