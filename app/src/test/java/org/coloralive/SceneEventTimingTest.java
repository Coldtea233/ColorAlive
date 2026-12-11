package org.coloralive;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class SceneEventTimingTest {
    @Test public void visibleAnimatedSceneCatchesUpToItsEventTime() {
        assertEquals(45, SceneEventTiming.elapsed(1_000, 1_045, true, true));
    }

    @Test public void hiddenWallpaperStartsWhenItBecomesVisible() {
        assertEquals(0, SceneEventTiming.elapsed(1_000, 1_500, true, false));
    }

    @Test public void nonAnimatedRestoreDoesNotCatchUp() {
        assertEquals(0, SceneEventTiming.elapsed(1_000, 1_500, false, true));
    }

    @Test public void futureOrMissingEventCannotProduceNegativeElapsedTime() {
        assertEquals(0, SceneEventTiming.elapsed(1_100, 1_000, true, true));
        assertEquals(0, SceneEventTiming.elapsed(0, 1_000, true, true));
    }
}
