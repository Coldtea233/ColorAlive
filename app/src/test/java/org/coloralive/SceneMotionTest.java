package org.coloralive;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class SceneMotionTest {
    @Test public void revealFollowsTheSphereRotationDirection() {
        assertEquals(150, LensRotationHandoff.angleAt(160, -40, 250, 950, -360), .001f);
        assertEquals(122, LensRotationHandoff.angleAt(160, -40, 950, 1000, -360), .001f);
    }

    @Test public void revealSnapsUprightWhenExpansionCompletes() {
        assertEquals(-360, LensRotationHandoff.angleAt(160, -40, 950, 950, -360), .001f);
        assertEquals(-360, LensRotationHandoff.angleAt(160, -40, 1100, 950, -360), .001f);
    }

    @Test public void negativePlayTimeKeepsTheStartingAngle() {
        assertEquals(160, LensRotationHandoff.angleAt(160, -40, -1, 950, -360), .001f);
    }
}
