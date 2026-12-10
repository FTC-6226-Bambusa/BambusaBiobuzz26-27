package org.firstinspires.ftc.teamcode.Bambusa.Autos;

import com.pedropathing.api.Paths;
import com.pedropathing.api.PoseFactory;
import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.pedropathing.ivy.Command;
import com.pedropathing.ivy.Scheduler;
import static com.pedropathing.ivy.Scheduler.schedule;
import static com.pedropathing.ivy.commands.Commands.waitMs;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.follow;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Conveyor;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Launcher;
import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Pather;
import org.firstinspires.ftc.teamcode.pedro.Constants;

@Autonomous(name = "Hive Up")
public class HiveUp extends LinearOpMode {

    private Follower follower;

    private final PoseFactory poseFactory = PoseFactory.degrees();

    private final Pose start = poseFactory.of(86.4581, 132.5613, 270);
    private final Pose launch = poseFactory.of(82.7739, 127.912, 270);
    private final Pose point2 = poseFactory.of(132.1226, 45.2754, 270);
    private final Pose point2Control1 = poseFactory.of(123.0557, 104.2656, 0);

    Launcher launcher;
    Conveyor conveyor;

    // Autonomous routine scheduled sequentially
    public Command autoRoutine() {
        return sequential(
                follow(follower, launch()),
                waitMs(Settings.AUTO.SUBSYSTEMS.LAUNCHING_DURATION),

                conveyor.takeoutCommand(),
                waitMs(Settings.AUTO.SUBSYSTEMS.TAKEOUT_DELAY),

                conveyor.enableCommand(),
                waitMs(Settings.AUTO.SUBSYSTEMS.TAKEOUT_MS),

                launcher.disableCommand(),
                conveyor.disableCommand(),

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
            launcher.enableAuto();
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

    public Path launch() {
        return Paths.line(start, launch).constant(launch);
    }

    public Path path2() {
        return Paths.curve(launch, point2Control1, point2).constant(point2);
    }
}