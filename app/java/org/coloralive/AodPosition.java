package org.coloralive;

final class AodPosition {
    static final float SAIL_ANCHOR_Y = .335f;
    static final float FRAME_ANCHOR_Y = .315f;
    static final float DEFAULT_ANCHOR_Y = .40f;
    private static final float VERTICAL_TRAVEL = .42f;

    static boolean adjustable(int style) {
        return style == 0 || PhotoStyle.supported(style);
    }

    static float legacyAnchorY(int style) {
        return style == 0 ? SAIL_ANCHOR_Y : FRAME_ANCHOR_Y;
    }

    static float clampX(float x) {
        return Float.isFinite(x) ? Math.max(-.30f, Math.min(.30f, x)) : 0f;
    }

    static float clampOffsetY(int style, float offset) {
        return Float.isFinite(offset) ? Math.max(-.30f, Math.min(maxOffsetY(style), offset)) : 0f;
    }

    static float maxOffsetY(int style) {
        return DEFAULT_ANCHOR_Y + VERTICAL_TRAVEL;
    }

    static float resolveY(float anchor, float offset) {
        return offset == 0 ? anchor : Math.max(-VERTICAL_TRAVEL, Math.min(.46f, anchor - offset));
    }

    static float regionAnchorY(int style, float regionY) {
        return regionY + (DEFAULT_ANCHOR_Y - legacyAnchorY(style));
    }

    static float legacySailOffset(float offset) {
        if (!Float.isFinite(offset)) return 0f;
        float oldOffset = Math.max(-.30f, Math.min(SAIL_ANCHOR_Y + VERTICAL_TRAVEL, offset));
        float oldY = Math.min(.38f, SAIL_ANCHOR_Y - oldOffset);
        return DEFAULT_ANCHOR_Y - oldY;
    }
}
