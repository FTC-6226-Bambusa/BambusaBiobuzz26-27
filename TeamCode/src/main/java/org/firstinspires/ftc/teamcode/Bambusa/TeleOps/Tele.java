package org.firstinspires.ftc.teamcode.Bambusa.TeleOps;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;

import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Controls;
import org.firstinspires.ftc.teamcode.Bambusa.Managers.Preparation;
import org.firstinspires.ftc.teamcode.Bambusa.Managers.Robot;

// TODO: Set hardware map configuration from | Servo -> CR Servo
// TODO: Fix IMU rotation to prevent weird rotational drifting
// TODO: Add haptic feedback and lights for launcher feedback


/*
* TODO (Limelight):
*   Most of the scripts should be offloaded to the limelight, make the code on the control hub as simple as possible.
*   The limelight should work in "pipelines" which each hold different types of data
*   Each pipeline will have an API for: getImage, getText, getDoubles (double[])
*   Each pipeline will also have a method of accepting inputs. The pipeline should update simply by doing LimelightConnection.update(double[] or String).
*   To set the pipeline, similar to a regular limelight, there should be a function for LimelightConnection.setPipeline(int)
*   Inside the update function, there should either be a String or a variadic argument for double[], both accepted as inputs to run the pipeline. No inputs should also be accepted.
*   Everytime the pipeline runs, it runs the scripts necessary to fill in the data for getImage, getText, and getDoubles.
*       - For example, for the brightness test, the limelight, when updated, would output the brightness values to the double[], and getDoubles would return that.
*       - For every other API (e.g. getImage) which is not required, it should just return null upon request.
*       - Should not cache every frame, getters automatically turn to null if they are not modified the next frame.
*       - Another example would be the limelight recorder. Rather than having the recording code on the robot, the code would be on a specific limelight pipeline.
*         When updating, the control hub would call getImage, and then the image would be threaded together into a video on the control hub.
*       - Practically, all the control hub needs to do is find the pipeline, update the inputs using update(inputs here), and use the API to download the results (getImage, getText, getDoubles).
*       - Note: Pipelines should be able to be selected through either int or String name.
*   Within the limelight, there should be a folder for each pipeline. Within that folder, there should be a script which is specifically called when llConnection.update(inputs here) is called, which accepts the inputs and updates the outputs.
*       - Important note about setPipeline(int) or setPipeline(String), it is essentially an API function as well. If the pipeline doesn't exist within the limelight, it should output false, true if otherwise.
*   In total, there should be only one class handling the limelight connection, LLConnection, on the control hub.
*       - LLConnection represents the connection to a single limelight. This connection should be able to have these functions:
*           * update(double[] or String)
*           * setPipeline(int)
*           * getImage() -> returns image
*           * getText() -> returns String
*           * getDoubles() -> returns double[]
*       - And the limelight would receive the pipeline number/name and inputs
*           * Locate the correct pipeline folder by its number or name
*           * Run the update script with the inputs
*           * Update the values for getImage, getText, and getDoubles which are cleared every frame
*           * If needed, has functions to start up / stop the limelight
*           * Pipelines should run as fast as possible (try using optimized C++ for the limelight end)
* */

@TeleOp(name = "goated teleop", group = "TeleOp")
public class Tele extends OpMode {
    Preparation preparation;
    Controls controls;
    Robot robot;

    @Override
    public void init() {
        // Preparation
        preparation = new Preparation(hardwareMap);
        preparation.init(telemetry);

        // Controls
        controls = new Controls(gamepad1, gamepad2);

        // Robot
        robot = new Robot(hardwareMap);
        robot.init(telemetry);
    }

    @Override
    public void init_loop() {
        preparation.init_loop(controls);
    }

    @Override
    public void loop() {
        preparation.run();
        robot.run(controls);
    }

    @Override
    public void stop() {
        robot.stop();
    }
}