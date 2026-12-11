package org.coloralive;

/** Integrated quadratic velocity decay, independent of frame rate. */
final class AodMotionWindow {
    static final int DURATION_MS=3000;
    static final int FIRST_FRAME_TIMEOUT_MS = 4500;
    private static final long DURATION_NANOS = DURATION_MS * 1_000_000L;
    private long start = -1;
    private boolean waiting, anchored;
    private float initialAngle, initialVelocity;

    void enter() {
        start = -1;
        waiting = true;
        anchored = false;
    }

    boolean begin(long nanos) {
        if (!waiting) return false;
        start = nanos;
        waiting = false;
        return true;
    }

    void leave() {
        start = -1;
        waiting = false;
        anchored = false;
    }

    boolean running(long nanos) {
        return waiting || start >= 0 && nanos - start < DURATION_NANOS;
    }

    void anchor(float angle, float velocity) {
        if (anchored) return;
        initialAngle = angle;
        initialVelocity = velocity;
        anchored = true;
    }

    float angleAt(long nanos) {
        return start < 0 ? initialAngle : (float)(initialAngle + initialVelocity * integral(nanos));
    }

    float equivalentSeconds(long from, long to) {
        if (start < 0 || to <= from) return 0;
        return (float)(integral(to) - integral(from));
    }

    private double integral(long nanos) {
        double t = Math.max(0, Math.min(1, (nanos-start)/(double)DURATION_NANOS));
        // Integrate 1 - t^2 so the first visible frames retain most of the initial speed.
        return t * (1 - t*t/3) * DURATION_MS / 1000.0;
    }
}
