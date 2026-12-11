package org.coloralive;

/** Keep a visible wallpaper transition on the same uptime timeline as SystemUI. */
final class SceneEventTiming {
    private SceneEventTiming() {}

    static long elapsed(long eventUptime, long nowUptime, boolean animate, boolean visible) {
        if (!animate || !visible || eventUptime <= 0) return 0;
        return Math.max(0, nowUptime - eventUptime);
    }
}
