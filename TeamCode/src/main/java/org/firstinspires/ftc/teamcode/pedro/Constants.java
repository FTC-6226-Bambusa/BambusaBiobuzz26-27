package org.firstinspires.ftc.teamcode.pedro;

import com.pedropathing.algorithm.Foresight;
import com.pedropathing.algorithm.ForesightConfig;
import com.pedropathing.controllers.Controller;
import com.pedropathing.follower.Follower;
import com.pedropathing.math.Matrix;
import com.pedropathing.math.Vector2D;
import com.pedropathing.revhub.drivetrains.Mecanum;
import com.pedropathing.revhub.drivetrains.MecanumConfig;
import com.pedropathing.revhub.localizers.ThreeWheelConfig;
import com.pedropathing.revhub.localizers.ThreeWheelLocalizer;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.teamcode.Bambusa.Config.Settings;

public class Constants {
    public static MecanumConfig drivetrainConfig = new MecanumConfig(c -> {
        c.frontLeftName.set(Settings.DRIVE.NAMES.FL);
        c.frontRightName.set(Settings.DRIVE.NAMES.FR);
        c.backLeftName.set(Settings.DRIVE.NAMES.BL);
        c.backRightName.set(Settings.DRIVE.NAMES.BR);
        c.frontLeftDirection.set(Settings.DRIVE.DIRECTIONS.FL);
        c.frontRightDirection.set(Settings.DRIVE.DIRECTIONS.FR);
        c.backLeftDirection.set(Settings.DRIVE.DIRECTIONS.BL);
        c.backRightDirection.set(Settings.DRIVE.DIRECTIONS.BR);
    });

    public static ThreeWheelConfig localizerConfig = new ThreeWheelConfig(c -> {
        c.leftEncoderName.set(Settings.PATHER.NAMES.LEFT);
        c.rightEncoderName.set(Settings.PATHER.NAMES.RIGHT);
        c.strafeEncoderName.set(Settings.PATHER.NAMES.STRAFE);
        c.leftPodY.set(Settings.PATHER.POSITIONS.LEFT);
        c.rightPodY.set(Settings.PATHER.POSITIONS.RIGHT);
        c.strafePodX.set(Settings.PATHER.POSITIONS.STRAFE);
        c.forwardTicksToInches.set(0.001999);
        c.strafeTicksToInches.set(0.0019999);
        c.turnTicksToRadians.set(0.001999);
        c.leftEncoderDirection.set(Settings.PATHER.DIRECTIONS.LEFT);
        c.rightEncoderDirection.set(Settings.PATHER.DIRECTIONS.RIGHT);
        c.strafeEncoderDirection.set(Settings.PATHER.DIRECTIONS.STRAFE);
    });

    public static ForesightConfig foresightConfig = new ForesightConfig(c -> {
        Controller primaryTranslationalForward = Controller.proportional(0.5011045322273021);
        Controller secondaryTranslationalForward = Controller.proportional(0.1851447348982843);
        Controller primaryTranslationalLateral = Controller.proportional(0.5797100141414884);
        Controller secondaryTranslationalLateral = Controller.proportional(0.21418736008841618);

        c.forwardTranslational.set(Controller.piecewise(secondaryTranslationalForward).put(2.5, primaryTranslationalForward));
        c.strafeTranslational.set(Controller.piecewise(secondaryTranslationalLateral).put(2.5, primaryTranslationalLateral));

        c.coast.set(Controller.proportionalFeedforward(0.012366372926725093));
        c.brake.set(Controller.proportionalFeedforward(0.010511416987716328));

        c.headingFeedback.set(Controller.proportional(4.266094357489311));
        c.headingBrakeCoefficients.set(Vector2D.cartesian(0.04722650956973315, 0.004892449102780619));

        c.linearBrakeCoefficients.set(Matrix.diag(0.07962195365322905, 0.06750189271231397));
        c.quadraticBrakeCoefficients.set(Matrix.diag(0.001199185990023172, 0.0013166278596511557));

        c.maxAchievableForwardVelocity.set(83.75177675664513);
        c.maxAchievableStrafeVelocity.set(68.04856327060608);
        c.naturalForwardDeceleration.set(46.2);
        c.naturalStrafeDeceleration.set(76.3);
    });

    public static Follower create(HardwareMap h) {
         return new Follower(
                 new ThreeWheelLocalizer(h, localizerConfig),
                 new Mecanum(h, drivetrainConfig),
                 new Foresight(foresightConfig)
         );
    }
}