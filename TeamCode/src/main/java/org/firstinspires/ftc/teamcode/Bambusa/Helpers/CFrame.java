package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;

public class CFrame {
    private static final AngleUnit ANGLE_UNIT = AngleUnit.DEGREES;

    public double x, y, z;
    public double pitch, yaw, roll;

    public CFrame(double x, double y, double z, double pitch, double yaw, double roll) {
        this.x = x;
        this.y = y;
        this.z = z;

        this.pitch = pitch;
        this.yaw = yaw;
        this.roll = roll;
    }

    public void translateLocal(double x, double y, double z) {
        double p = ANGLE_UNIT.toRadians(this.pitch);
        double yw = ANGLE_UNIT.toRadians(this.yaw);
        double r = ANGLE_UNIT.toRadians(this.roll);

        double cp = Math.cos(p), sp = Math.sin(p);
        double cy = Math.cos(yw), sy = Math.sin(yw);
        double cr = Math.cos(r), sr = Math.sin(r);

        // Roll
        double x1 = x * cr + z * sr;
        double y1 = y;
        double z1 = -x * sr + z * cr;

        // Pitch
        double x2 = x1;
        double y2 = y1 * cp - z1 * sp;
        double z2 = y1 * sp + z1 * cp;

        // Yaw
        double x3 = x2 * cy - y2 * sy;
        double y3 = x2 * sy + y2 * cy;
        double z3 = z2;

        this.x += x3;
        this.y += y3;
        this.z += z3;
    }
}