package org.coloralive;

/** Continue the AOD spin through the wake reveal, then reset upright at full screen. */
final class LensRotationHandoff {
    private LensRotationHandoff() {}

    static float angleAt(
            float startAngle,
            float degreesPerSecond,
            long playTimeMs,
            long revealDurationMs,
            float uprightAngle) {
        if (playTimeMs >= revealDurationMs) return uprightAngle;
        return startAngle + degreesPerSecond * Math.max(0, playTimeMs) / 1000f;
    }
}
