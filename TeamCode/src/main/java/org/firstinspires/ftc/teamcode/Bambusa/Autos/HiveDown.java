package org.firstinspires.ftc.teamcode.Bambusa.Autos;

import com.pedropathing.api.Paths;
import com.pedropathing.api.PoseFactory;
import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.pedropathing.ivy.Command;
import com.pedropathing.ivy.Scheduler;
import static com.pedropathing.ivy.Scheduler.schedule;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.follow;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.pedropathing.paths.interpolator.Interpolator;

import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Conveyor;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Launcher;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Pather;
import org.firstinspires.ftc.teamcode.pedro.Constants;

@Autonomous(name = "Hive Down")
public class HiveDown extends LinearOpMode {

    private Follower follower;

    private final PoseFactory poseFactory = PoseFactory.degrees();

    private final Pose start = poseFactory.of(83.2759, 9.248, 90);
    private final Pose path1 = poseFactory.of(83.2182, 23.7671, 90);
    private final Pose point2 = poseFactory.of(131.4371, 24.9137, 90);

    Launcher launcher;
    Conveyor conveyor;

    // Autonomous routine scheduled sequentially
    public Command autoRoutine() {
        return sequential(
                // Enable both subsystems at start of autonomous
                follow(follower, path1()),
                follow(follower, path2())
        );
    }

    @Override
    public void runOpMode() {
        // Initialize subsystems with motors off during init
        launcher = new Launcher(hardwareMap);
        conveyor = new Conveyor(hardwareMap);

        launcher.init(telemetry);
        conveyor.init(telemetry);

        // Initialize follower
        follower = Constants.create(hardwareMap);
        follower.setPose(start);
        follower.update();

        Scheduler.reset();

        waitForStart();

        // Schedule full auto command sequence
        schedule(autoRoutine());

        while (opModeIsActive()) {
            follower.update();
            Scheduler.execute();

            telemetry.addData("x", follower.pose().x());
            telemetry.addData("y", follower.pose().y());
            telemetry.addData("heading", follower.pose().heading());

            if (follower.currentPath() != null) {
                telemetry.addData("Current path distance remaining", follower.distanceToEndpoint());
                telemetry.addData("Path number", follower.pathIndex());
            }

            telemetry.update();
        }

        // Stop all motors after autonomous period ends
        launcher.stop();
        conveyor.stop();
        Scheduler.reset();

        // Save follower position
        Pather.storedPose = follower.pose();
    }

    public Path path1() {
        return Paths.line(start, path1).constant(path1);
    }

    public Path path2() {
        return Paths.line(path1, point2).constant(point2);
    }
}