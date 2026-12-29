package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.PIDFCoefficients;
import com.qualcomm.robotcore.util.ElapsedTime;
import com.qualcomm.robotcore.util.Range;

public class PID {
    public DcMotorEx motor;
    public double p, i, d, s;

    private double integral = 0;
    private double lastError = 0;

    private final ElapsedTime timer = new ElapsedTime();

    public PID(DcMotorEx motor, double p, double i, double d, double s) {
        this.motor = motor;
        this.motor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);

        this.p = p;
        this.i = i;
        this.d = d;
        this.s = s;

        timer.reset();
    }

    public PID(DcMotorEx motor, PIDFCoefficients c) {
        this(motor, c.p, c.i, c.d, c.f);
    }

    public void setVelocity(double target) {
        if (target == 0) {
            stop();
            return;
        }

        double error = target - motor.getVelocity();
        applyPID(error, s * Math.signum(target));
    }

    public void setPosition(double target) {
        setPosition(target, 0);
    }

    public void setPosition(double target, double feedforward) {
        double error = target - motor.getCurrentPosition();
        applyPID(error, (s * Math.signum(error)) + feedforward);
    }

    private void applyPID(double error, double feedforward) {
        double seconds = timer.seconds();
        timer.reset();

        double derivative = 0;

        if (seconds > 0 && seconds <= 0.2) {
            derivative = (error - lastError) / seconds;

            if (i != 0) {
                double maxIntegral = 1.0 / Math.abs(i);
                integral = Range.clip(integral + error * seconds, -maxIntegral, maxIntegral);
            }
        }

        lastError = error;

        double output = (p * error) + (i * integral) + (d * derivative) + feedforward;
        motor.setPower(Range.clip(output, -1.0, 1.0));
    }

    public void reset() {
        integral = 0;
        lastError = 0;
        timer.reset();
    }

    public void stop() {
        motor.setPower(0);
        reset();
    }
}