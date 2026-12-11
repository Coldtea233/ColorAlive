package org.coloralive;

import org.junit.Test;
import static org.junit.Assert.*;

public final class WallpaperTimingTest {
    private static final long SECOND = 1_000_000_000L;

    @Test public void stopAfterExactlyThreeSecondsWithIrregularFrames() {
        AodMotionWindow window = new AodMotionWindow();
        window.enter();
        assertTrue(window.begin(SECOND));
        long[] frames = {SECOND, SECOND + 13_000_000L, SECOND + 114_000_000L,
                SECOND + 508_000_000L, 2 * SECOND, SECOND + 3 * SECOND};
        float total = 0;
        for (int i = 1; i < frames.length; i++) total += window.equivalentSeconds(frames[i - 1], frames[i]);
        assertEquals(2f, total, .000001f);
        assertTrue(window.running(SECOND + 3 * SECOND - 1));
        assertFalse(window.running(SECOND + 3 * SECOND));
        assertEquals(0, window.equivalentSeconds(SECOND + 3 * SECOND, 4 * SECOND), 0);
        window.leave();
        assertEquals(0, window.equivalentSeconds(SECOND, 4 * SECOND), 0);
    }

    @Test public void quadraticBrakeKeepsItsEntryAngleAndVelocityAcrossMissedFrames() {
        AodMotionWindow window = new AodMotionWindow();
        window.enter();
        window.anchor(-120f, -40f);
        assertTrue(window.begin(SECOND));
        assertEquals(-120f, window.angleAt(SECOND), .00001f);
        assertEquals(-149.375f, window.angleAt(SECOND + 3 * SECOND / 4), .00001f);
        assertEquals(-175f, window.angleAt(SECOND + 3 * SECOND / 2), .00001f);
        assertEquals(-200f, window.angleAt(SECOND + 3 * SECOND), .00002f);
        window.anchor(-160f, -20f);
        assertEquals(-200f, window.angleAt(SECOND + 4 * SECOND), 0);
    }

    @Test public void delayedFirstAodFrameStillGetsTheFullBrakeAndDoesNotRestart() {
        AodMotionWindow window = new AodMotionWindow();
        window.enter();
        window.anchor(-120f, -40f);
        long firstVisibleFrame = SECOND + 1_200_000_000L;
        assertTrue(window.running(firstVisibleFrame));
        assertEquals(-120f, window.angleAt(firstVisibleFrame), 0);
        assertTrue(window.begin(firstVisibleFrame));
        assertFalse(window.begin(firstVisibleFrame + SECOND / 4));
        assertTrue(window.angleAt(firstVisibleFrame + 3 * SECOND / 2) < -170f);
        assertFalse(window.running(firstVisibleFrame + 3 * SECOND));
        assertEquals(window.angleAt(firstVisibleFrame + 3 * SECOND),
                window.angleAt(firstVisibleFrame + 4 * SECOND), 0);
        window.leave();
        assertFalse(window.begin(firstVisibleFrame + 4 * SECOND));
    }

    @Test public void panoramicAodTransitionCoversTheLongerBrakeWindow() {
        AodTransitionWindow minimum = AodTransitionWindow.prepare(
                true, "PROCESS_TYPE_PANORAMIC_AOD", false, 500);
        assertNotNull(minimum);
        assertEquals(AodMotionWindow.DURATION_MS, minimum.screenMs);
        assertEquals(3_500, AodTransitionWindow.prepare(
                true, "PROCESS_TYPE_PANORAMIC_AOD", false, 3_500).screenMs);
        assertNull(AodTransitionWindow.prepare(
                false, "PROCESS_TYPE_PANORAMIC_AOD", false, 500));
    }

    @Test public void failedOrStaleHookLayoutUsesTheCurrentOffset() {
        AodRegion area = AodRegion.create(0, 1080, 2400, 248, 224, 832, 576);
        assertNotNull(area);
        assertEquals(area.sceneX(), area.sailX(5, 0), .000001f);
        float anchor = AodPosition.regionAnchorY(0, area.sceneY());
        assertEquals(anchor, area.sailY(5, 0), .000001f);
        float movedX = area.sceneX() + .18f;
        float moved = anchor - .24f;
        AodRegion versioned = area.adjusted(5, movedX, moved);
        assertEquals(movedX, versioned.sailX(5, .18f), .000001f);
        assertEquals(moved, versioned.sailY(5, .24f), .000001f);
        assertEquals(.30f, versioned.sailX(6, .30f), .000001f);
        assertEquals(.46f, versioned.sailY(6, -.30f), .000001f);
    }

    @Test public void cropKeepsTheFocusAndResetsToCenterCover() {
        PhotoViewport viewport = new PhotoViewport();
        viewport.dimensions(4000, 2000, 1080, 2400);
        float focus = viewport.left() + viewport.width() * .75f;
        viewport.scale(2, .75f, .5f);
        assertEquals(focus, viewport.left() + viewport.width() * .75f, .000001f);
        viewport.drag(20, -20);
        assertTrue(viewport.left() >= 0);
        assertTrue(viewport.top() + viewport.height() <= 1.000001f);
        viewport.reset();
        assertEquals(1f, viewport.zoom(), 0);
        assertEquals(.5f, viewport.centerX(), 0);
        assertEquals(.5f, viewport.centerY(), 0);
    }

    @Test public void adjustableAodStylesReachTheBottomBeyondTheirDefaultAnchor() {
        for (int style : new int[]{0, 1, 2, 3, 4, 5}) {
            float anchor = AodPosition.DEFAULT_ANCHOR_Y;
            assertTrue(AodPosition.adjustable(style));
            assertEquals(.10f, .5f - AodPosition.resolveY(anchor, 0), .000001f);
            assertEquals(anchor, AodPosition.regionAnchorY(style, AodPosition.legacyAnchorY(style)), .000001f);
            assertEquals(0f, AodPosition.resolveY(anchor, anchor), 0f);
            assertEquals(-.42f, AodPosition.resolveY(anchor, AodPosition.clampOffsetY(style, 1f)), .000001f);
        }
        assertFalse(AodPosition.adjustable(101));
        assertFalse(AodPosition.adjustable(-1));
    }

    @Test public void legacyIndependentSailKeepsItsPositionOnTheNewScale() {
        float anchor = AodPosition.DEFAULT_ANCHOR_Y;
        assertEquals(.335f, AodPosition.resolveY(anchor, AodPosition.legacySailOffset(0f)), .000001f);
        assertEquals(.38f, AodPosition.resolveY(anchor, AodPosition.legacySailOffset(-.30f)), .000001f);
        assertEquals(-.42f, AodPosition.resolveY(anchor, AodPosition.legacySailOffset(1f)), .000001f);
    }
}
