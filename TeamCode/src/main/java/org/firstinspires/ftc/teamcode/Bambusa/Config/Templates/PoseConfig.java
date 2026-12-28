package org.firstinspires.ftc.teamcode.Bambusa.Config.Templates;

import com.pedropathing.math.Pose;

public class PoseConfig {
    public double x, y, h;

    public PoseConfig(double x, double y, double h) {
        this.x = x;
        this.y = y;
        this.h = h;
    }

    public Pose toPose() {
        return new Pose(x, y, h);
    }
}