package org.coloralive;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class AnimationDurationTest {
    @Test public void defaultPercentPreservesOriginalDuration() {
        assertEquals(1000, AnimationDuration.scale(1000, AnimationDuration.DEFAULT_PERCENT));
        assertEquals(1500, AnimationDuration.scale(1500, AnimationDuration.DEFAULT_PERCENT));
    }

    @Test public void scalesDurationsAndKeepsZeroLengthTracks() {
        assertEquals(500, AnimationDuration.scale(1000, 50));
        assertEquals(1500, AnimationDuration.scale(1000, 150));
        assertEquals(0, AnimationDuration.scale(0, 200));
    }

    @Test public void clampsUnsupportedPercentages() {
        assertEquals(500, AnimationDuration.scale(1000, 0));
        assertEquals(2000, AnimationDuration.scale(1000, 500));
    }
}
