package org.coloralive;

import android.animation.*;

/** Starts a renderer animator at the original SystemUI event time. */
final class AnimationTimeline {
    private AnimationTimeline() {}

    static void start(Animator animator, long elapsed) {
        animator.start();
        if (elapsed <= 0) return;
        long total = animator.getTotalDuration();
        long playTime = total == Animator.DURATION_INFINITE ? elapsed : Math.min(elapsed, total);
        if (animator instanceof AnimatorSet) {
            ((AnimatorSet) animator).setCurrentPlayTime(playTime);
        } else if (animator instanceof ValueAnimator) {
            ((ValueAnimator) animator).setCurrentPlayTime(playTime);
        }
    }
}
