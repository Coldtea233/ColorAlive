package org.coloralive;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.util.FloatProperty;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Random;

/** Android animator and matrix port of the official photo scenes. Owned by the EGL looper. */
final class SceneMotion {
    // Packet layout shared with native/renderer.rs. Matrices retain official coordinates here.
    static final int COUNT=60, LENS=3, GLASS=13, GROUND=19, FULL=21, MASK=23,
            PHOTO_MATRIX=25, DECOR_MATRIX=41, SAIL_CROP=58;
    private static final float SAIL_DEGREES_PER_SECOND = -40f;
    // Lens: blur, scale, distortion, decorator alpha/angle, x/y, speed, ripple, photo angle.
    final float[] values=new float[COUNT];
    private final ByteBuffer packet=ByteBuffer.allocateDirect(COUNT*4).order(ByteOrder.nativeOrder());
    private final FloatBuffer floats=packet.asFloatBuffer();
    private final SceneMatrices matrices;
    private final int aod,lock,home;
    private final boolean textureTracks;
    private final float expandedScale;
    private final float aodBlurRadius;
    private int durationPercent=AnimationDuration.DEFAULT_PERCENT;
    private final Random random=new Random();
    private AnimatorSet animation;
    private ValueAnimator sailHomeHandoff;
    private float sailHomeWeight;
    private ObjectAnimator positionX,positionY;
    private float positionStartX,positionStartY;
    private long lastFrame;
    private float aodX,aodY=.335f;
    private int mode;
    private boolean awakeEffectHandoff;
    private static final Interpolator DEFAULT=new AccelerateDecelerateInterpolator();
    private static final Interpolator LINEAR=new LinearInterpolator();
    private static final Interpolator EASE=path(.33f,0,.67f,1);
    private static final Interpolator EXPAND=path(.13f,.04f,0,1);
    private static final Interpolator COLLAPSE=path(.37f,.04f,.04f,1);
    private static final Interpolator DISTORT=path(0,.5f,0,1);
    private static final Interpolator ROTATE=path(.17f,0,.67f,1);
    private static final FloatProperty<SceneMotion>[] PROPERTIES=properties();

    SceneMotion(int width,int height,int mode,int aod,int lock,int home) {
        this(width,height,mode,aod,lock,home,true);
    }
    SceneMotion(int width,int height,int mode,int aod,int lock,int home,boolean textureTracks) {
        this(width,height,mode,aod,lock,home,textureTracks,22f);
    }
    SceneMotion(int width,int height,int mode,int aod,int lock,int home,boolean textureTracks,float aodBlurRadius) {
        this.textureTracks=textureTracks;
        this.aodBlurRadius=aodBlurRadius;
        this.mode=mode;this.aod=aod;this.lock=lock;this.home=home;
        double aspect = (double) height / width;
        float officialScale = "2.33".equals(new DecimalFormat("#.##").format(aspect)) ? 1.3f : 1.24f;
        // Keep the final lens edge (including its feather) outside every corner.
        expandedScale = Math.max(officialScale, (float) (Math.hypot(1, aspect) * .5 + .002));
        matrices=new SceneMatrices(width,height);
        values[mode]=1;
        System.arraycopy(lensState(mode),0,values,LENS,10);
        values[LENS+9]=-360;
        System.arraycopy(glassState(mode),0,values,GLASS,6);
        values[GROUND]=values[GROUND+1]=mode==1?0:1;
        values[FULL]=values[FULL+1]=mode==0?1:0;
        // Slot 58 is the crop weight for Sail and the blend flag for other styles.
        values[SAIL_CROP]=aod==0&&mode!=0?0:1;
        values[59]=1; // Packet ABI version.
    }

    private static Interpolator path(float a,float b,float c,float d) {return new PathInterpolator(a,b,c,d);}
    @SuppressWarnings("unchecked") private static FloatProperty<SceneMotion>[] properties() {
        FloatProperty<SceneMotion>[] result=new FloatProperty[COUNT];
        for(int i=0;i<COUNT;i++) {
            final int slot=i;
            result[i]=new FloatProperty<SceneMotion>("sceneValue"+i) {
                public Float get(SceneMotion scene){return scene.values[slot];}
                public void setValue(SceneMotion scene,float value){scene.values[slot]=value;}
            };
        }
        return result;
    }
    private float[] lensState(int scene) {
        if(scene==0)return new float[]{aodBlurRadius,.22f,9,1,0,aodX,aodY,1,0,Float.NaN};
        return new float[]{0,expandedScale,0,0,-149,0,0,0,1.24f,-360};
    }
    private float[] glassState(int scene) {
        float width=scene==1?(lock==2?.05f:.04f):(lock==2?.072f:.076f);
        return new float[]{scene==0?.87f:1,width,width,scene==1?0:1,
                scene==1?.03f:0,scene==1&&lock==2?.007f:0};
    }
    static int transition(int from,int to) {
        if(from==0)return to==1?0:2;
        if(to==0)return from==1?1:3;
        return from==1?4:5;
    }
    private ObjectAnimator track(int slot,float target,long duration,Interpolator curve) {
        ObjectAnimator animator=ObjectAnimator.ofFloat(this,PROPERTIES[slot],values[slot],target);
        animator.setDuration(duration);animator.setInterpolator(curve);return animator;
    }
    void setDurationPercent(int percent){durationPercent=percent;}
    private void lens(ArrayList<Animator> tracks,int tr,int next) {
        float[] target=lensState(next);
        long[] ms={1000,1000,1000,1000,1000,1000,1000,1000,1000,1000};
        Interpolator[] curves={DEFAULT,DEFAULT,DEFAULT,DEFAULT,DEFAULT,DEFAULT,DEFAULT,DEFAULT,DEFAULT,DEFAULT};
        long rippleDelay=0;
        float angleStart=values[LENS+9];
        if(tr==0||tr==2) {
            ms[0]=183;curves[0]=EASE;ms[3]=33;curves[3]=EASE;
            ms[1]=ms[5]=ms[6]=tr==0?950:1000;
            curves[1]=curves[5]=curves[6]=tr==0?EXPAND:path(0,0,0,1);
            ms[2]=tr==0?800:900;curves[2]=DISTORT;
            ms[8]=tr==0?950:1000;curves[8]=EASE;
            // Keep rotating in the AOD direction while the wallpaper expands, then snap upright.
            ms[9]=0;curves[9]=ROTATE;ms[7]=0;
        } else if(tr==1||tr==3) {
            for(int i=0;i<8;i++)ms[i]=650;
            curves[0]=path(.17f,0,.83f,1);curves[3]=EASE;
            curves[4]=path(.37f,.02f,.04f,1);
            curves[1]=curves[5]=curves[6]=COLLAPSE;curves[2]=EASE;
            rippleDelay=650;ms[8]=0;
        } else if(tr==4) {
            ms[0]=values[0]>0?183:3840;curves[0]=EASE;
            ms[1]=ms[5]=ms[6]=650;curves[1]=curves[5]=curves[6]=EXPAND;
            ms[2]=600;curves[2]=DISTORT;ms[8]=650;curves[8]=EASE;
            ms[9]=24;curves[9]=ROTATE;
        } else {
            ms[0]=0;curves[0]=EASE;curves[8]=EASE;
            ms[9]=24;curves[9]=ROTATE;ms[7]=0;
        }
        // Match the official builder's order, including its idle angle animator for AOD.
        for(int i:new int[]{0,1,2,8,3,4,5,6,7,9}) {
            if(Float.isNaN(target[i])) {tracks.add(ValueAnimator.ofFloat(0,1));continue;}
            if(i==9&&(tr==0||tr==2)) {
                ValueAnimator rotation=new ValueAnimator();
                rotation.setFloatValues(0,1);
                rotation.setDuration(ms[1]);
                rotation.setInterpolator(LINEAR);
                rotation.addUpdateListener(a->values[LENS+9]=LensRotationHandoff.angleAt(
                        angleStart,SAIL_DEGREES_PER_SECOND,a.getCurrentPlayTime(),rotation.getDuration(),target[9]));
                tracks.add(rotation);
                continue;
            }
            ObjectAnimator animator;
            if(i==9){animator=ObjectAnimator.ofFloat(this,PROPERTIES[LENS+9],angleStart,target[9]);animator.setDuration(ms[i]);animator.setInterpolator(curves[i]);}
            else animator=track(LENS+i,target[i],ms[i],curves[i]);
            if(i==5){positionX=animator;positionStartX=values[LENS+5];}
            if(i==6){positionY=animator;positionStartY=values[LENS+6];}
            if(i==8)animator.setStartDelay(rippleDelay);
            tracks.add(animator);
        }
    }
    private void glass(ArrayList<Animator> tracks,int tr,int next) {
        float[] target=glassState(next);
        for(int i=0;i<6;i++) {
            long ms;Interpolator curve;
            if(tr==0||tr==5) {
                ms=i==3?(tr==0&&lock==2?470:425):850;curve=path(.23f,.09f,.16f,1);
            } else if(tr==2) {ms=200;curve=path(.23f,.09f,.16f,1);}
            else if(tr==3) {ms=i==0?800:200;curve=path(.1f,0,.3f,1);}
            else {ms=i<4?1500:700;curve=i==0?path(.22f,.66f,.15f,1):path(.48f,.22f,.46f,1);}
            tracks.add(track(GLASS+i,target[i],ms,curve));
        }
    }
    private void ground(ArrayList<Animator> tracks,int tr,int next) {
        final float first=values[GROUND],second=values[GROUND+1],target=next==1?0:1;
        ValueAnimator animator=ValueAnimator.ofFloat(0,1);
        animator.setDuration(tr==0||tr==5?1500:200);animator.setInterpolator(LINEAR);
        animator.addUpdateListener(a->{float t=(float)a.getAnimatedValue();values[GROUND]=first+(target-first)*t;values[GROUND+1]=second+(target-second)*t;});
        if(tr==1||tr==4)animator.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator a){if(values[GROUND+1]>.999){values[MASK]=random.nextFloat()*100;values[MASK+1]=random.nextFloat()*100;}}
        });
        tracks.add(animator);
    }
    private void full(ArrayList<Animator> tracks,int tr,int next) {
        if(tr>3)return; // Official full-AOD controller has no lock/home animator.
        for(int i=0;i<2;i++) {
            long ms;Interpolator curve;
            if(tr==0){ms=250;curve=i==0?path(.4f,0,.2f,1):path(.78f,.01f,.89f,.57f);}
            else if(tr==1){ms=1300;curve=path(.19f,1.91f,.47f,1.02f);}
            else if(tr==2){ms=250;curve=path(.4f,0,.2f,1);}
            else {ms=800;curve=path(.25f,.1f,.25f,1);}
            tracks.add(track(FULL+i,next==0?1:0,ms,curve));
        }
    }
    long blendDuration(int tr) {
        long[] a=aod==0?new long[]{950,650,1000,650,650,300}:
                aod==101?new long[]{250,1200,350,350,300,300}:new long[]{400,400,400,400,400,400};
        long[] l=lock==0?new long[]{250,250,250,250,400,400}:
                lock>=4?new long[]{250,250,250,250,500,500}:
                lock==3?new long[]{1500,200,200,200,200,1500}:new long[]{850,200,200,200,500,850};
        long[] h={250,250,250,250,500,500};
        return tr<2?Math.max(a[tr],l[tr]):tr<4?Math.max(a[tr],h[tr]):Math.max(l[tr],h[tr]);
    }
    boolean isAwakeEffectHandoff(int next) {
        return mode!=0 && next!=0 && mode!=next && (aod==0 || values[0]==0)
                && home>=7 && home<=10;
    }
    float weight(int scene) {
        if (sailHomeHandoff == null || scene == 0) return values[scene];
        float transferred = values[1] * sailHomeWeight;
        return scene == 1 ? values[1] - transferred : values[2] + transferred;
    }
    boolean awakeEffectHandoff() {
        return awakeEffectHandoff;
    }
    // Also used by the on-device differential test to seek the real Android animators.
    AnimatorSet prepare(int next) {
        if(next<0||next>2)throw new IllegalArgumentException("scene "+next);
        if(!active())lastFrame=0;
        if(animation!=null)animation.cancel();
        if(sailHomeHandoff!=null){
            sailHomeHandoff.cancel();
            float homeWeight = weight(2);
            values[1] = weight(1);
            values[2] = homeWeight;
            sailHomeHandoff=null;
            sailHomeWeight=0;
        }
        int previous=mode,tr=transition(previous,next);
        if(aod==0 && previous==2 && values[0]==0 && !awakeEffectHandoff){
            // Match the desktop pose that was actually drawn before folding back to AOD.
            values[2]+=values[1];
            values[1]=0;
        }
        awakeEffectHandoff=isAwakeEffectHandoff(next);
        ArrayList<Animator> tracks=new ArrayList<>();
        if(aod==0)lens(tracks,tr,next);else if(aod==101)full(tracks,tr,next);
        if(textureTracks){if(lock==1||lock==2)glass(tracks,tr,next);else if(lock==3)ground(tracks,tr,next);}
        final float[] source={values[0],values[1],values[2]};
        long duration=blendDuration(tr);
        Interpolator blendCurve=tr==2||tr==3||awakeEffectHandoff?EASE:LINEAR;
        ValueAnimator blend=ValueAnimator.ofFloat(0,1);
        blend.setDuration(duration);blend.setInterpolator(blendCurve);
        blend.addUpdateListener(a->{float t=(float)a.getAnimatedValue();for(int i=0;i<3;i++)values[i]=source[i]+((next==i?1:0)-source[i])*t;});
        tracks.add(blend);
        if(aod==0){
            tracks.add(track(SAIL_CROP,next==0?1:0,duration,t->{
                float remaining=1f-Math.min(blendCurve.getInterpolation(t)/.65f,1f);
                return 1f-remaining*remaining;
            }));
        }
        AnimationDuration.scaleTracks(tracks,durationPercent);
        animation=new AnimatorSet();animation.playTogether(tracks);
        mode=next;return animation;
    }
    void change(int next){change(next,0);}
    void change(int next,long animationElapsed){
        if(mode==next)return;
        if(aod==0 && mode==1 && next==2 && values[0]>0 && transitionActive()){
            // Keep the running wake geometry, including its exact velocity.
            mode=2;
            awakeEffectHandoff=true;
            sailHomeHandoff=ValueAnimator.ofFloat(0,1);
            sailHomeHandoff.setDuration(blendDuration(4));
            sailHomeHandoff.setInterpolator(EASE);
            sailHomeHandoff.addUpdateListener(a->sailHomeWeight=(float)a.getAnimatedValue());
            AnimationTimeline.start(sailHomeHandoff,animationElapsed);
            return;
        }
        AnimationTimeline.start(prepare(next),animationElapsed);
    }
    /** Switch composition owner without creating a second texture timeline. */
    void preserveMode(int next){mode=next;}
    void finish(){
        if(animation!=null)animation.end();
        if(sailHomeHandoff!=null)sailHomeHandoff.end();
    }
    boolean active(){return transitionActive()||aod==0&&mode==0;}
    boolean transitionActive(){
        return animation!=null&&animation.isStarted()||sailHomeHandoff!=null&&sailHomeHandoff.isStarted();
    }
    void pause(boolean paused){
        lastFrame=0;
        if(animation!=null){if(paused)animation.pause();else animation.resume();}
        if(sailHomeHandoff!=null){if(paused)sailHomeHandoff.pause();else sailHomeHandoff.resume();}
    }
    void close(){
        if(animation!=null)animation.cancel();
        if(sailHomeHandoff!=null)sailHomeHandoff.cancel();
        lastFrame=0;
    }
    void advance(long frameNanos) {
        advance(frameNanos,1f);
    }
    void advance(long frameNanos,float speed) {
        advance(frameNanos, speed, null);
    }
    void anchorAodBrake(AodMotionWindow brake) {
        if (aod != 0) return;
        float spin = values[LENS+7];
        // The awake pose has no visible spinning lens. Start its reveal at the normal AOD speed.
        brake.anchor(values[LENS+9], SAIL_DEGREES_PER_SECOND * (spin > 0 ? spin : 1f));
    }
    void advance(long frameNanos,float speed,AodMotionWindow brake) {
        if (brake != null && aod == 0) {
            anchorAodBrake(brake);
            values[LENS+9] = brake.angleAt(frameNanos) % 360f;
        } else if (lastFrame != 0 && frameNanos >= lastFrame && aod == 0 && values[LENS+7] > 0) {
            values[LENS+9] = (values[LENS+9] + SAIL_DEGREES_PER_SECOND * values[LENS+7]
                    * (frameNanos - lastFrame) / 1_000_000_000f * speed) % 360f;
        }
        lastFrame=frameNanos;
        if(mode==0&&(animation==null||!animation.isStarted())){values[LENS+5]=aodX;values[LENS+6]=aodY;}
    }
    void aodPosition(float x,float y){aodX=x;aodY=y;if(mode==0&&(animation==null||!animation.isStarted())){values[LENS+5]=x;values[LENS+6]=y;}}
    void followClock(float x,float y){
        aodPosition(x,y);
        if(mode==0&&animation!=null&&animation.isStarted()){
            // Keep the original play time/curve, retarget only the moving ColorOS anchor.
            if(positionX!=null){positionX.setFloatValues(positionStartX,x);if(animation.getCurrentPlayTime()>=positionX.getTotalDuration())values[LENS+5]=x;}
            if(positionY!=null){positionY.setFloatValues(positionStartY,y);if(animation.getCurrentPlayTime()>=positionY.getTotalDuration())values[LENS+6]=y;}
        }
    }
    ByteBuffer packet() {
        matrices.write(values);
        floats.position(0);
        floats.put(values);
        if(sailHomeHandoff!=null){
            floats.put(1,weight(1));
            floats.put(2,weight(2));
        }else if(mode==2 && values[1]>0 && !awakeEffectHandoff && (aod!=0 || values[0]==0)) {
            // The desktop owns the awake portion on unlock. Keep the AOD weight
            // so a direct fingerprint unlock can finish its expansion.
            floats.put(1,0);
            floats.put(2,values[1]+values[2]);
        }
        packet.position(0);
        return packet;
    }
}
