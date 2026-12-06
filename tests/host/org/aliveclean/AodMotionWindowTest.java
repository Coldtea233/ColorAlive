package org.aliveclean;
public final class AodMotionWindowTest {
    public static void main(String[] args){
        AodMotionWindow clock=new AodMotionWindow();
        if(clock.running(0))throw new AssertionError("not entered");
        clock.enter(1_000_000_000L);
        float early=clock.equivalentSeconds(1_000_000_000L,1_250_000_000L);
        float late=clock.equivalentSeconds(1_750_000_000L,2_000_000_000L);
        if(early<=late||late<=0)throw new AssertionError("deceleration");
        if(!clock.running(1_999_999_999L)||clock.running(2_000_000_000L))throw new AssertionError("bounded end");
        if(clock.equivalentSeconds(2_000_000_000L,3_000_000_000L)!=0)throw new AssertionError("stationary");
        if(Math.abs(clock.equivalentSeconds(0,3_000_000_000L)-1f/3)>1e-6f)
            throw new AssertionError("frame-independent total rotation");
        clock.enter(5_000_000_000L);
        if(!clock.running(5_000_000_000L))throw new AssertionError("next sleep");
        clock.leave();if(clock.running(6_000_000_000L))throw new AssertionError("wake cancels");
        System.out.println("AOD countdown checks passed: 8");
    }
}
