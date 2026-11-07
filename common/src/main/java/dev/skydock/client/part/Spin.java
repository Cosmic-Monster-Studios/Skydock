package dev.skydock.client.part;

/** A turning piece's angle and speed, eased toward a target speed at a bounded rate so it spins up and coasts down smoothly. */
final class Spin {
    double angle, speed, time = Double.NaN;

    /** Moves {@code speed} toward {@code target} by at most {@code rate} rev/s per second, turns {@code angle} by it, and returns the angle in degrees. */
    double advance(double nowTicks, double target, double rate) {
        if (Double.isNaN(time)) { time = nowTicks; return angle; }
        double dt = Math.clamp((nowTicks - time) / 20, 0, .25);
        time = nowTicks;
        double step = rate * dt;
        speed += Math.clamp(target - speed, -step, step);
        angle = (angle + speed * dt * 360) % 360;
        return angle;
    }
}
