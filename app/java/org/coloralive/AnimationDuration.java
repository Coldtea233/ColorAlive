package org.coloralive;

import android.animation.Animator;
import android.content.SharedPreferences;

final class AnimationDuration {
    static final String PREFERENCE_KEY = "animation_duration_percent";
    static final int DEFAULT_PERCENT = 100;
    static final int MIN_PERCENT = 50;
    static final int MAX_PERCENT = 200;

    private AnimationDuration() {}

    static int read(SharedPreferences preferences) {
        return clamp(preferences.getInt(PREFERENCE_KEY, DEFAULT_PERCENT));
    }

    static int clamp(int percent) {
        return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, percent));
    }

    static long scale(long duration, int percent) {
        if (duration <= 0) return duration;
        return Math.max(1, Math.round(duration * clamp(percent) / 100.0));
    }

    static void scaleTracks(Iterable<Animator> tracks, int percent) {
        if (percent == DEFAULT_PERCENT) return;
        for (Animator track : tracks) {
            track.setDuration(scale(track.getDuration(), percent));
            track.setStartDelay(scale(track.getStartDelay(), percent));
        }
    }
}
