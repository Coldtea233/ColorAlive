package org.coloralive;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.opengl.*;
import android.os.*;
import android.util.Log;
import android.view.Surface;
import android.view.Choreographer;
import java.io.*;
import java.nio.ByteBuffer;

/** All EGL, native handles and textures belong to this single worker. */
final class RenderLoop {
    private static final long AWAKE_SETTLE_MS=1500;
    private final Context context;
    private final WallpaperStore store;
    private final SharedPreferences appearance;
    private volatile SceneOptions previewOptions;
    private long revision=-1;
    private final HandlerThread thread=new HandlerThread("AliveGL");
    private final Handler handler;
    private final java.util.concurrent.ExecutorService decoder=java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> pendingDecode;
    private long renderRequest;
    private EGLDisplay display=EGL14.EGL_NO_DISPLAY;
    private EGLContext egl=EGL14.EGL_NO_CONTEXT;
    private EGLSurface window=EGL14.EGL_NO_SURFACE;
    private long scene;
    private SceneOptions renderedOptions;
    private boolean sailContinuousAod;
    private SceneMotion motion;
    private TextureMotion textureMotion;
    private FrameMotion frameMotion;
    private final FrameSample frameSample=new FrameSample();
    private MaskFrames masks;
    private Choreographer choreographer;
    private final VsyncPacer pacer=new VsyncPacer();
    private boolean framePosted;
    private long frameTime;
    private int photo,decorator,width,height,mode=1;
    private int[] auxiliary=new int[7];
    private int homeWidth,homeHeight;
    private float aspect=1;
    private boolean visible=true;
    private boolean backdropCovered;
    private boolean stateReported;
    private long clockToken,seenClockToken;
    private long modeChangedAt=SystemClock.uptimeMillis();
    private long awakeSettleMs=AWAKE_SETTLE_MS;
    private final Runnable clockFallback=()->reportClock(false);
    private final AodMotionWindow aodMotion=new AodMotionWindow();
    private final boolean preview;
    private AodRegion aodRegion;
    private int displayId;
    private volatile boolean closed;
    private final Runnable renderTask=()->render(frameTime);
    // Queue GL work after all animation callbacks for this vsync have run.
    private final Choreographer.FrameCallback frame=this::onVsync;
    private final Runnable reloadTask=()->reloadScene();
    RenderLoop(Context context){this(context,false);}
    RenderLoop(Context context,boolean preview){
        this.context=context.getApplicationContext();this.preview=preview;store=WallpaperStore.get(context);
        appearance=this.context.getSharedPreferences("appearance",Context.MODE_PRIVATE);
        thread.start();handler=new Handler(thread.getLooper());
    }
    void preview(SceneOptions options){previewOptions=options;reload();}
    void attach(Surface surface,int w,int h){handler.post(()->{release();if(!surface.isValid()||w<1||h<1)return;try{init(surface,w,h);schedule();}catch(Exception e){Log.e("AliveClean","Renderer initialization failed",e);release();}});}
    void detach(){handler.post(this::release);}
    void mode(int next){mode(next,true);}
    void clockTransition(long token){handler.post(()->{
        if(preview||token==seenClockToken)return;
        handler.removeCallbacks(clockFallback);seenClockToken=token;clockToken=token;
        if(token!=0){
            if(renderingVisible())schedule();
            else if(mode==1&&!backdropCovered)handler.postDelayed(clockFallback,600);
            else reportClock(false);
        }
    });}
    private void reportClock(boolean submitted){
        handler.removeCallbacks(clockFallback);
        long token=clockToken;clockToken=0;
        if(token!=0&&!preview){{if(Diagnostics.TRACE)Log.i("AliveClean","Frame clock token="+token+" submitted="+submitted);}SceneChannel.frameReady(token,submitted);}
    }
    void aodRegion(AodRegion region,int display){
        if(region==null||region.displayId!=display)return;
        handler.post(()->{displayId=display;aodRegion=region;applyAodRegion();schedule();});
    }
    private void applyAodRegion(){
        if(motion==null)return;
        boolean hasRegion=aodRegion!=null&&aodRegion.fits(displayId,width,height);
        if(frameMotion!=null){
            boolean useRegion=hasRegion&&renderedOptions.aod!=1;
            float x=useRegion?aodRegion.sceneX():0f;
            float y=useRegion?AodPosition.regionAnchorY(renderedOptions.aod,aodRegion.sceneY()):AodPosition.DEFAULT_ANCHOR_Y;
            frameMotion.aodPosition(AodRegion.sailX(x,renderedOptions.frameOffsetX),
                    AodPosition.resolveY(y,renderedOptions.frameOffsetY));
        }else if(renderedOptions.sail()){
            motion.followClock(hasRegion?aodRegion.sailX(revision,renderedOptions.sailX):renderedOptions.sailX,
                    hasRegion?aodRegion.sailY(revision,renderedOptions.sailOffset)
                            :AodPosition.resolveY(AodPosition.DEFAULT_ANCHOR_Y,renderedOptions.sailOffset));
        }else if(hasRegion){
            motion.followClock(aodRegion.sceneX(),aodRegion.sceneY());
        }
    }
    private void finishAwakePose(){
        if(textureMotion!=null)textureMotion.finish();
        if(frameMotion!=null)frameMotion.finish();
        if(motion!=null)motion.finish();
    }
    void mode(int next,boolean animate){mode(next,animate,SystemClock.uptimeMillis());}
    void mode(int next,boolean animate,long eventTime){handler.post(()->{
        long animationElapsed=0;
        if(mode!=next){
            long nowUptime=SystemClock.uptimeMillis();
            animationElapsed=SceneEventTiming.elapsed(eventTime,nowUptime,animate,renderingVisible());
            if(Diagnostics.TRACE)Log.i("AliveClean","Scene timeline mode="+next+" visible="+renderingVisible()+" eventDelayMs="+animationElapsed);
            if(next==0&&mode!=0&&!renderingVisible()&&nowUptime-modeChangedAt>awakeSettleMs)finishAwakePose();
            int durationPercent=AnimationDuration.read(appearance);
            awakeSettleMs=AnimationDuration.scale(AWAKE_SETTLE_MS,durationPercent);
            if(motion!=null)motion.setDurationPercent(durationPercent);
            if(textureMotion!=null)textureMotion.setDurationPercent(durationPercent);
            if(frameMotion!=null)frameMotion.setDurationPercent(durationPercent);
            modeChangedAt=nowUptime;
            stateReported=false;frameSample.clear();
            if(next==0){
                aodMotion.enter();
                if (!animate && nowUptime - eventTime >= AodMotionWindow.FIRST_FRAME_TIMEOUT_MS) {
                    // A restored engine on an already static AOD does not replay the arrival.
                    aodMotion.leave();
                }
                if(motion!=null&&renderedOptions.sail()&&!sailContinuousAod)motion.anchorAodBrake(aodMotion);
            }
            else aodMotion.leave();
        }
        mode=next;
        if(textureMotion!=null){
            // The native pass brings in the filter while keeping its glass pattern fixed.
            boolean settleHiddenTexture=motion!=null&&motion.weight(next)<=0
                    &&(motion.isAwakeEffectHandoff(next)
                        ||renderedOptions.sail()&&next==2&&renderedOptions.lock!=renderedOptions.home-6);
            textureMotion.change(next,animate,settleHiddenTexture,animationElapsed);
            textureMotion.pause(next==0&&!renderingVisible());
        }
        if(motion!=null){
            if(frameMotion!=null){
                frameMotion.change(next,motion,animationElapsed);
                if(!animate)frameMotion.finish();
                if(!renderingVisible())frameMotion.pause(true);
            }
            motion.change(next,animationElapsed);
            if(!animate)motion.finish();
            if(!renderingVisible())motion.pause(true);
        }
        schedule();
    });}
    private boolean renderingVisible(){return visible&&!backdropCovered;}
    void backdrop(boolean covered){handler.post(()->{if(preview||backdropCovered==covered)return;backdropCovered=covered;updateRenderActivity();});}
    void visible(boolean value){handler.post(()->{if(visible==value)return;visible=value;if(value)reloadScene();updateRenderActivity();});}
    private void updateRenderActivity(){
        boolean active=renderingVisible();
        if(textureMotion!=null)textureMotion.pause(!active&&mode==0);
        if(motion!=null)motion.pause(!active);if(frameMotion!=null)frameMotion.pause(!active);stopFrames();
        if(active){
            if(mode==2&&SystemClock.uptimeMillis()-modeChangedAt>awakeSettleMs)finishAwakePose();
            pacer.reset();schedule();
        }else{frameSample.clear();if(clockToken!=0&&(mode!=1||backdropCovered))reportClock(false);}
    }
    void resumeDisplay(){handler.post(()->{
        if(!renderingVisible())return;
        // A pending vsync may belong to the previous display power state.
        // Re-arm once per display-state change, not on every sensor sample.
        stopFrames();pacer.reset();schedule();
    });}
    void reload(){if(!closed){handler.removeCallbacks(reloadTask);handler.post(reloadTask);}}
    private void reloadScene(){
        if(scene==0)return;
        SceneOptions options=previewOptions;
        WallpaperStore.Active active=options==null?store.active():null;
        if(active!=null&&active.revision==revision)return;
        if(active!=null)options=active.options;
        if(renderedOptions!=null&&sameScene(renderedOptions,options)){
            ++renderRequest;
            if(pendingDecode!=null)pendingDecode.cancel(false);
            if(active!=null)revision=active.revision;
            if (options.home == SceneOptions.HOME_GAUSSIAN && renderedOptions.homeBlurRadius != options.homeBlurRadius) {
                NativeScene.homeBlurScale(scene, options.homeBlurRadius / SceneOptions.HOME_BLUR_DEFAULT);
            }
            setSailOptions(options);
            applyAodRegion();schedule();return;
        }
        long request=++renderRequest;
        if(pendingDecode!=null)pendingDecode.cancel(false);
        SceneOptions requested=options;
        long nextRevision=active==null?-1:active.revision;
        pendingDecode=decoder.submit(()->{
            Bitmap[] photos=new Bitmap[4];
            try{
                photos[0]=decodePhoto(requested.photo);
                if(requested.customFrame())photos[1]=decodePhoto(requested.framePhoto);
                if(separateHome(requested))photos[2]=decodePhoto(requested.homePhoto);
                String sample=sailTexture(requested);
                if(requested.sail()&&!sample.isEmpty())photos[3]=decodePhoto(sample);
                if(handler.post(()->{
                    try{
                        if(!closed&&request==renderRequest&&
                                (nextRevision<0||store.active().revision==nextRevision))
                            replaceScene(requested,nextRevision,photos);
                    }finally{recycle(photos);}
                }))return;
            }catch(Exception error){
                Log.e("AliveClean","Wallpaper assets could not be loaded",error);
                if(!preview&&nextRevision>=0)handler.post(()->reportFailure(request,nextRevision));
            }
            recycle(photos);
        });
    }
    private void reportFailure(long request,long failedRevision){
        if(!closed&&request==renderRequest&&store.active().revision==failedRevision)store.renderFailed(failedRevision);
    }
    private static boolean sameScene(SceneOptions old,SceneOptions next){
        return old.aod==next.aod&&old.lock==next.lock&&old.home==next.home&&old.color==next.color
                &&old.followLock==next.followLock&&old.photo.equals(next.photo)&&old.homePhoto.equals(next.homePhoto)
                &&old.framePair==next.framePair&&old.framePhoto.equals(next.framePhoto)
                &&old.aodBlurRadius==next.aodBlurRadius
                &&old.sailSample.equals(next.sailSample)
                &&old.sailOriginal.equals(next.sailOriginal)
                &&old.sailSquare==next.sailSquare
                &&old.sailCropX==next.sailCropX&&old.sailCropY==next.sailCropY&&old.sailCropZoom==next.sailCropZoom
                &&old.lockCropX==next.lockCropX&&old.lockCropY==next.lockCropY&&old.lockCropZoom==next.lockCropZoom
                &&old.frameX==next.frameX&&old.frameY==next.frameY&&old.frameSize==next.frameSize&&old.frameAngle==next.frameAngle;
    }
    private void setSailOptions(SceneOptions options){
        if(mode==0&&sailContinuousAod&&!options.sailContinuousAod)aodMotion.enter();
        renderedOptions=options;
        sailContinuousAod=options.sail()&&options.sailContinuousAod;
    }
    private static void recycle(Bitmap[] photos){for(Bitmap image:photos)if(image!=null)image.recycle();}
    void close(){if(closed)return;closed=true;handler.post(()->{release();decoder.shutdownNow();thread.quitSafely();});}
    private void schedule(){if(renderingVisible()&&scene!=0&&choreographer!=null&&!framePosted){framePosted=true;choreographer.postFrameCallback(frame);}}
    private void onVsync(long time){framePosted=false;frameTime=time;handler.post(renderTask);}
    private void stopFrames(){if(choreographer!=null)choreographer.removeFrameCallback(frame);framePosted=false;handler.removeCallbacks(renderTask);}
    private void createScene(SceneOptions options,Bitmap[] photos)throws IOException{
        renderedOptions=options;
        sailContinuousAod=options.sail()&&options.sailContinuousAod;
        int lock=options.lock,home=options.home;
        scene=NativeScene.create(width,height,mode,options.aod,lock,home);
        if(scene==0)throw new IllegalStateException("Native scene creation failed; see shader log");
        if (home == SceneOptions.HOME_GAUSSIAN) {
            NativeScene.homeBlurScale(scene, options.homeBlurRadius / SceneOptions.HOME_BLUR_DEFAULT);
        }
        motion=new SceneMotion(width,height,mode,PhotoStyle.supported(options.aod)?-1:options.aod,lock,home,false,options.aodBlurRadius);
        textureMotion=new TextureMotion(width,height,mode,lock,home);
        if(PhotoStyle.supported(options.aod)){
            PhotoStyle style=PhotoStyle.get(options.aod);
            frameMotion=new FrameMotion(width,height,mode,options.pairedFrame(),style,
                    style.id==1?options.aodBlurRadius:style.blur);
            if(options.customFrame()){
                auxiliary[5]=loadPhoto(options.framePhoto,false,photos==null?null:photos[1]);
                NativeScene.texture(scene,5,auxiliary[5],homeWidth,homeHeight);
                NativeScene.frameCrop(scene,options.frameX,options.frameY,options.frameSize,options.frameAngle,options.pairedFrame());
            }
            int[] id=new int[1];GLES30.glGenTextures(1,id,0);auxiliary[0]=id[0];GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,id[0]);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_RGB,1,1,0,GLES30.GL_RGB,GLES30.GL_UNSIGNED_BYTE,ByteBuffer.allocateDirect(3));
            NativeScene.texture(scene,0,id[0],style.size,style.size);
            // A decoded mask belongs to the current animation sample. Deferring
            // its upload to the next vsync would advance the timeline first and
            // repeatedly miss that mask, leaving the old shape until the end.
            masks=new MaskFrames(context.getAssets(),handler,()->{if(renderingVisible()&&scene!=0)render(frameTime);},style);
        }
        applyAodRegion();
        choreographer=Choreographer.getInstance();pacer.reset();
        NativeScene.tint(scene,options.color);
        String sample=sailTexture(options);
        if(options.sail()&&!sample.isEmpty()){
            auxiliary[6]=loadPhoto(sample,false,photos==null?null:photos[3]);
            NativeScene.texture(scene,6,auxiliary[6],homeWidth,homeHeight);
            if(sample.equals(options.sailOriginal)){
                // Clamp older square selections to the restored display-aspect viewport.
                PhotoViewport selection=new PhotoViewport();
                selection.dimensions(homeWidth,homeHeight,width,height);
                selection.restore(options.sailCropX,options.sailCropY,options.sailCropZoom);
                NativeScene.sailCrop(scene,selection.centerX(),selection.centerY(),selection.zoom(),
                    options.lockCropX,options.lockCropY,options.lockCropZoom);
            }
        }
        if(separateHome(options)){
            auxiliary[4]=loadPhoto(options.homePhoto,false,photos==null?null:photos[2]);NativeScene.texture(scene,4,auxiliary[4],homeWidth,homeHeight);
        }
        if(options.lock==3||options.home==9){loadAuxiliary(1,"shader/photo/lock/groundGlass/gray.png",false);loadAuxiliary(2,"shader/photo/lock/groundGlass/mask.png",true);}
        if(options.aod==101)loadAuxiliary(3,"shader/photo/aod/fullAod/gray.png",false);
    }
    private boolean separateHome(SceneOptions options){
        return !options.pairedFrame()&&!options.followLock&&!options.homePhoto.equals(options.photo)
                &&new File(context.getFilesDir(),options.homePhoto).isFile();
    }
    private void replaceScene(SceneOptions options,long nextRevision,Bitmap[] photos){
        long oldScene=scene;
        int oldPhoto=photo,oldHomeWidth=homeWidth,oldHomeHeight=homeHeight;
        float oldAspect=aspect;
        int[] oldTextures=auxiliary;
        SceneMotion oldMotion=motion;
        TextureMotion oldTextureMotion=textureMotion;
        FrameMotion oldFrame=frameMotion;
        MaskFrames oldMasks=masks;
        SceneOptions oldOptions=renderedOptions;
        scene=0;photo=0;auxiliary=new int[7];motion=null;textureMotion=null;
        frameMotion=null;masks=null;
        try{
            photo=loadPhoto(options.photo,true,photos[0]);
            createScene(options,photos);
            if(motion!=null&&oldMotion!=null&&oldOptions.sail()&&options.sail()){
                motion.values[SceneMotion.LENS+9]=oldMotion.values[SceneMotion.LENS+9];
                if(mode==0&&oldOptions.sailContinuousAod&&!options.sailContinuousAod)aodMotion.enter();
            }
        }catch(Exception error){
            disposeScene(scene,photo,auxiliary,motion,textureMotion,frameMotion,masks);
            scene=oldScene;photo=oldPhoto;auxiliary=oldTextures;motion=oldMotion;textureMotion=oldTextureMotion;
            frameMotion=oldFrame;masks=oldMasks;renderedOptions=oldOptions;
            aspect=oldAspect;homeWidth=oldHomeWidth;homeHeight=oldHomeHeight;
            sailContinuousAod=oldOptions.sail()&&oldOptions.sailContinuousAod;
            Log.e("AliveClean","Wallpaper switch failed",error);
            if(!preview&&nextRevision>=0)reportFailure(renderRequest,nextRevision);
            schedule();return;
        }
        disposeScene(oldScene,oldPhoto,oldTextures,oldMotion,oldTextureMotion,oldFrame,oldMasks);
        frameSample.clear();revision=nextRevision;schedule();
    }
    private static void disposeScene(long scene,int photo,int[] textures,SceneMotion motion,TextureMotion texture,
            FrameMotion frame,MaskFrames masks){
        if(motion!=null)motion.close();
        if(texture!=null)texture.close();
        if(frame!=null)frame.close();
        if(masks!=null)masks.close();
        if(scene!=0)NativeScene.destroy(scene);
        if(photo!=0)GLES30.glDeleteTextures(1,new int[]{photo},0);
        GLES30.glDeleteTextures(textures.length,textures,0);
    }
    private void loadAuxiliary(int slot,String path,boolean repeat)throws IOException{
        try(InputStream in=context.getAssets().open(path)){
            Bitmap b=BitmapFactory.decodeStream(in);if(b==null)throw new IOException("Invalid texture: "+path);
            try{auxiliary[slot]=upload(b);if(repeat){GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_REPEAT);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_REPEAT);}NativeScene.texture(scene,slot,auxiliary[slot],b.getWidth(),b.getHeight());}finally{b.recycle();}
        }
    }
    private void clearAuxiliary(){GLES30.glDeleteTextures(auxiliary.length,auxiliary,0);java.util.Arrays.fill(auxiliary,0);}
    private void init(Surface surface,int w,int h)throws IOException{
        WallpaperStore.Active active=previewOptions==null?store.active():null;
        SceneOptions options=active==null?previewOptions:active.options;
        width=w;height=h;display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version=new int[2];if(!EGL14.eglInitialize(display,version,0,version,1))throw new IllegalStateException("eglInitialize");
        EGLConfig config=WallpaperEgl.choose(display,EGL14.EGL_WINDOW_BIT);
        egl=EGL14.eglCreateContext(display,config,EGL14.EGL_NO_CONTEXT,new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,3,EGL14.EGL_NONE},0);
        window=EGL14.eglCreateWindowSurface(display,config,surface,new int[]{EGL14.EGL_NONE},0);
        if(!EGL14.eglMakeCurrent(display,window,window,egl))throw new IllegalStateException("eglMakeCurrent");
        EGL14.eglSwapInterval(display,1);photo=loadPhoto(options.photo,true,null);
        try(InputStream in=context.getAssets().open("shader/photo/aod/lensPhoto/lens_decorator.png")){Bitmap b=BitmapFactory.decodeStream(in);if(b==null)throw new IOException("Invalid decorator");decorator=upload(b);b.recycle();}
        createScene(options,null);revision=active==null?-1:active.revision;
    }
    private String sailTexture(SceneOptions options){
        if(options.sailSample.isEmpty())return "";
        return !options.sailOriginal.isEmpty()&&new File(context.getFilesDir(),options.sailOriginal).isFile()
            ?options.sailOriginal:options.sailSquare?"":options.sailSample;
    }
    private Bitmap decodePhoto(String name)throws IOException{
        File file=new File(context.getFilesDir(),name);Bitmap bitmap=null;
        if(file.exists()){android.graphics.ImageDecoder.Source source=android.graphics.ImageDecoder.createSource(file);bitmap=android.graphics.ImageDecoder.decodeBitmap(source,(decoder,info,s)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();float ratio=Math.min(1f,2048f/Math.max(w,h));decoder.setTargetSize(Math.max(1,(int)(w*ratio)),Math.max(1,(int)(h*ratio)));decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);});}
        else if(name.startsWith("library-"))throw new IOException("Missing wallpaper image "+name);
        if(bitmap==null){
            bitmap=Bitmap.createBitmap(1,2,Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.BLACK);
        }
        return bitmap;
    }
    private int loadPhoto(String name,boolean primary,Bitmap prepared)throws IOException{
        Bitmap bitmap=prepared==null?decodePhoto(name):prepared;
        try{
            if(primary)aspect=(float)bitmap.getWidth()/bitmap.getHeight();else{homeWidth=bitmap.getWidth();homeHeight=bitmap.getHeight();}
            return upload(bitmap);
        }finally{if(prepared==null)bitmap.recycle();}
    }
    private static int upload(Bitmap bitmap){
        int[] ids=new int[1];GLES30.glGenTextures(1,ids,0);GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,ids[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE);
        if(bitmap.hasAlpha()&&bitmap.isPremultiplied()){
            // getPixels returns straight ARGB; the effect shader performs alpha composition.
            int w=bitmap.getWidth(),h=bitmap.getHeight();int[] pixels=new int[w*h];bitmap.getPixels(pixels,0,w,0,0,w,h);
            ByteBuffer rgba=ByteBuffer.allocateDirect(pixels.length*4);
            for(int p:pixels)rgba.put((byte)(p>>16)).put((byte)(p>>8)).put((byte)p).put((byte)(p>>24));
            rgba.flip();GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_RGBA,w,h,0,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,rgba);
        }else GLUtils.texImage2D(GLES30.GL_TEXTURE_2D,0,bitmap,0);
        int error=GLES30.glGetError();
        if(ids[0]==0||error!=GLES30.GL_NO_ERROR){
            GLES30.glDeleteTextures(1,ids,0);
            throw new IllegalStateException("Wallpaper texture upload: 0x"+Integer.toHexString(error));
        }
        return ids[0];
    }
    private void render(long time){
        if(!renderingVisible()||scene==0)return;
        try{
            boolean resumedSample=frameMotion!=null&&frameSample.pending;
            boolean braking=mode==0&&renderedOptions.sail()&&!sailContinuousAod;
            motion.advance(time,1f,braking?aodMotion:null);
            if(frameMotion!=null){
                // Do not chase a newer animator sample while waiting for its mask:
                // a busy app can otherwise starve every intermediate mask until
                // the final one. Geometry, photo blend and paper share one sample.
                if(!frameSample.pending)frameSample.captureTextures(textureMotion);
                frameSample.capture(frameMotion,motion,SystemClock.uptimeMillis());
                if(!masks.upload(frameSample.mask,auxiliary[0])){if(!masks.failed())schedule();else reportClock(false);return;}
                if(!NativeScene.frame(scene,frameSample.effect))throw new IllegalStateException("Invalid frame effect packet");
            }
            if(Diagnostics.TRACE&&mode==0&&!stateReported&&motion.values[0]>.999f){stateReported=true;Log.i("AliveClean","AOD frame lensScale="+motion.values[4]+" x="+motion.values[8]+" y="+motion.values[9]+" viewport="+width+"x"+height+" photo="+photo);}
            boolean moving=textureMotion.active()||motion.transitionActive()||(frameMotion!=null?frameMotion.active():mode==0&&renderedOptions.sail()&&(!braking||aodMotion.running(time)));
            if(pacer.due(time)||!moving){
                if(!NativeScene.effects(scene,frameMotion==null?textureMotion.packet():frameSample.textures))throw new IllegalStateException("Invalid texture effect packet");
                if(!NativeScene.render(scene,photo,decorator,aspect,frameMotion==null?motion.packet():frameSample.base,mode))throw new IllegalStateException("Invalid native frame packet");
                if(!EGL14.eglSwapBuffers(display,window))throw new IllegalStateException("EGL swap error "+EGL14.eglGetError());
                // The AOD scene event can arrive while the display is dark or the lens is still collapsing.
                if (braking && motion.values[0] >= .9f && aodMotion.begin(System.nanoTime()) && !preview) {
                    SceneChannel.brakeStarted(SystemClock.uptimeMillis());
                }
                if(clockToken!=0&&mode==1){if(frameMotion==null)reportClock(false);else if(frameSample.expanded)reportClock(true);}
                if(frameMotion!=null){
                    if(Diagnostics.TRACE){long wait=SystemClock.uptimeMillis()-frameSample.capturedAt;if(wait>80)Log.i("AliveClean","Frame sample mask="+frameSample.mask+" waitMs="+wait);}
                    frameSample.clear();
                }
            }
            if(moving||frameSample.pending||resumedSample)schedule();
        }catch(Exception e){Log.e("AliveClean","Frame failed",e);release();}
    }
    private void closeFrame(){if(textureMotion!=null){textureMotion.close();textureMotion=null;}if(scene!=0)reportClock(false);frameSample.clear();if(frameMotion!=null){frameMotion.close();frameMotion=null;}if(masks!=null){masks.close();masks=null;}}
    private void release(){++renderRequest;if(pendingDecode!=null)pendingDecode.cancel(false);stopFrames();handler.removeCallbacks(clockFallback);handler.removeCallbacks(reloadTask);closeFrame();if(motion!=null){motion.close();motion=null;}if(display!=EGL14.EGL_NO_DISPLAY){if(scene!=0){NativeScene.destroy(scene);scene=0;}clearAuxiliary();GLES30.glDeleteTextures(2,new int[]{photo,decorator},0);photo=decorator=0;EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);if(window!=EGL14.EGL_NO_SURFACE)EGL14.eglDestroySurface(display,window);if(egl!=EGL14.EGL_NO_CONTEXT)EGL14.eglDestroyContext(display,egl);EGL14.eglTerminate(display);EGL14.eglReleaseThread();}display=EGL14.EGL_NO_DISPLAY;egl=EGL14.EGL_NO_CONTEXT;window=EGL14.EGL_NO_SURFACE;}
}
