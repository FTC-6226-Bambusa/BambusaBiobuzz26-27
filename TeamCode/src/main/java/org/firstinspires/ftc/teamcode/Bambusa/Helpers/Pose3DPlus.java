package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose3D;
import org.firstinspires.ftc.robotcore.external.navigation.Position;
import org.firstinspires.ftc.robotcore.external.navigation.YawPitchRollAngles;

import java.util.ArrayList;
import java.util.List;

// I am NOT doing all this matrix math just to translate something based off its local coordinates bruh ;-;
public class Pose3DPlus extends Pose3D {
    public Pose3DPlus(Position position, YawPitchRollAngles orientation) {
        super(position, orientation);
    }

    public Pose3DPlus(Pose3D pose) {
        super(pose.getPosition(), pose.getOrientation());
    }

    public Pose3DPlus translateLocal(double dx, double dy, double dz) {
        double[][] r = toRotationMatrix();

        double worldDx = r[0][0] * dx + r[0][1] * dy + r[0][2] * dz;
        double worldDy = r[1][0] * dx + r[1][1] * dy + r[1][2] * dz;
        double worldDz = r[2][0] * dx + r[2][1] * dy + r[2][2] * dz;

        Position newPos = new Position(
                position.unit,
                position.x + worldDx,
                position.y + worldDy,
                position.z + worldDz,
                position.acquisitionTime
        );
        return new Pose3DPlus(newPos, orientation);
    }

    public static Pose3DPlus translateLocal(Pose3D pose, double dx, double dy, double dz) {
        return new Pose3DPlus(pose).translateLocal(dx, dy, dz);
    }

    public static Pose3DPlus average(Pose3D... poses) {
        List<Pose3D> valid = new ArrayList<>();

        for (Pose3D p : poses) {
            if (p != null) valid.add(p);
        }

        if (valid.isEmpty()) return null;

        DistanceUnit targetUnit = valid.get(0).getPosition().unit;
        double sumX = 0, sumY = 0, sumZ = 0;
        long latestTime = 0;

        // Quaternion accumulator for wrap-safe orientation averaging
        double sumQw = 0, sumQx = 0, sumQy = 0, sumQz = 0;
        double[] refQ = null;

        for (Pose3D pose : valid) {
            Position p = pose.getPosition().toUnit(targetUnit);
            sumX += p.x;
            sumY += p.y;
            sumZ += p.z;
            latestTime = Math.max(latestTime, p.acquisitionTime);

            double[] q = matrixToQuaternion(toRotationMatrix(pose.getOrientation()));
            if (refQ == null) {
                refQ = q;
            } else {
                double dot = refQ[0] * q[0] + refQ[1] * q[1] + refQ[2] * q[2] + refQ[3] * q[3];
                if (dot < 0) {
                    q[0] = -q[0];
                    q[1] = -q[1];
                    q[2] = -q[2];
                    q[3] = -q[3];
                }
            }
            sumQw += q[0];
            sumQx += q[1];
            sumQy += q[2];
            sumQz += q[3];
        }

        int n = valid.size();
        Position avgPos = new Position(targetUnit, sumX / n, sumY / n, sumZ / n, latestTime);

        double norm = Math.sqrt(sumQw * sumQw + sumQx * sumQx + sumQy * sumQy + sumQz * sumQz);
        double[] avgQ = (norm > 1e-9)
                ? new double[]{sumQw / norm, sumQx / norm, sumQy / norm, sumQz / norm}
                : new double[]{1, 0, 0, 0};

        YawPitchRollAngles avgOri = matrixToYawPitchRoll(quaternionToMatrix(avgQ), latestTime);
        return new Pose3DPlus(avgPos, avgOri);
    }

    // Building rotation matrix
    public double[][] toRotationMatrix() {
        return toRotationMatrix(this.orientation);
    }

    public static double[][] toRotationMatrix(YawPitchRollAngles ori) {
        double yaw = ori.getYaw(AngleUnit.RADIANS);
        double pitch = ori.getPitch(AngleUnit.RADIANS);
        double roll = ori.getRoll(AngleUnit.RADIANS);

        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        double cr = Math.cos(roll), sr = Math.sin(roll);

        return new double[][]{
                {cy * cr - sy * sp * sr, -sy * cp, cy * sr + sy * sp * cr},
                {sy * cr + cy * sp * sr,  cy * cp, sy * sr - cy * sp * cr},
                {-cp * sr,                sp,      cp * cr}
        };
    }

    private static YawPitchRollAngles matrixToYawPitchRoll(double[][] r, long acquisitionTime) {
        double sinPitch = Math.max(-1.0, Math.min(1.0, r[2][1]));
        double pitch = Math.asin(sinPitch);

        double yaw, roll;
        if (Math.abs(Math.cos(pitch)) > 1e-6) {
            yaw = Math.atan2(-r[0][1], r[1][1]);
            roll = Math.atan2(-r[2][0], r[2][2]);
        } else {
            roll = 0.0;
            yaw = Math.atan2(r[1][0], r[0][0]);
        }

        return new YawPitchRollAngles(
                AngleUnit.RADIANS,
                yaw,
                pitch,
                roll,
                acquisitionTime
        );
    }

    private static double[] matrixToQuaternion(double[][] r) {
        double trace = r[0][0] + r[1][1] + r[2][2];
        double w, x, y, z;

        if (trace > 0) {
            double s = 0.5 / Math.sqrt(trace + 1.0);
            w = 0.25 / s;
            x = (r[2][1] - r[1][2]) * s;
            y = (r[0][2] - r[2][0]) * s;
            z = (r[1][0] - r[0][1]) * s;
        } else if (r[0][0] > r[1][1] && r[0][0] > r[2][2]) {
            double s = 2.0 * Math.sqrt(1.0 + r[0][0] - r[1][1] - r[2][2]);
            w = (r[2][1] - r[1][2]) / s;
            x = 0.25 * s;
            y = (r[0][1] + r[1][0]) / s;
            z = (r[0][2] + r[2][0]) / s;
        } else if (r[1][1] > r[2][2]) {
            double s = 2.0 * Math.sqrt(1.0 + r[1][1] - r[0][0] - r[2][2]);
            w = (r[0][2] - r[2][0]) / s;
            x = (r[0][1] + r[1][0]) / s;
            y = 0.25 * s;
            z = (r[1][2] + r[2][1]) / s;
        } else {
            double s = 2.0 * Math.sqrt(1.0 + r[2][2] - r[0][0] - r[1][1]);
            w = (r[1][0] - r[0][1]) / s;
            x = (r[0][2] + r[2][0]) / s;
            y = (r[1][2] + r[2][1]) / s;
            z = 0.25 * s;
        }
        return new double[]{w, x, y, z};
    }

    private static double[][] quaternionToMatrix(double[] q) {
        double w = q[0], x = q[1], y = q[2], z = q[3];
        return new double[][]{
                {1 - 2 * (y * y + z * z), 2 * (x * y - w * z),     2 * (x * z + w * y)},
                {2 * (x * y + w * z),     1 - 2 * (x * x + z * z), 2 * (y * z - w * x)},
                {2 * (x * z - w * y),     2 * (y * z + w * x),     1 - 2 * (x * x + y * y)}
        };
    }
}