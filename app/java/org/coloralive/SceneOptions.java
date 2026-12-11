package org.coloralive;

import android.content.SharedPreferences;
import org.json.JSONObject;

/** A complete snapshot; preview edits never change the applied snapshot. */
final class SceneOptions {
    static final String APPLIED="scene", DRAFT="scene.preview";
    static final int HOME_GAUSSIAN = 10, HOME_BLUR_DEFAULT = 100, HOME_BLUR_MAX = 200;
    static final String HOME_BLUR_RADIUS = "home_blur_radius";
    final int aod,lock,home,color;
    final float aodBlurRadius, homeBlurRadius;
    final String photo,homePhoto,framePhoto,sailSample;
    final String sailOriginal;
    final boolean sailSquare;
    final float sailCropX,sailCropY,sailCropZoom,lockCropX,lockCropY,lockCropZoom;
    static final String SAIL_OFFSET = "sail_offset";
    static final String SAIL_OFFSET_OVERRIDE = "sail_offset_override";
    static final String AOD_POSITIONS = "aod_position_overrides";
    final boolean followLock,framePair,sailContinuousAod;
    final float frameX,frameY,frameSize,frameAngle,sailOffset,sailX,frameOffsetX,frameOffsetY;

    SceneOptions(SharedPreferences prefs) {
        this(new JSONObject(prefs.getAll()));
    }

    SceneOptions(JSONObject config) {
        this(config,0f);
    }

    SceneOptions(JSONObject config,float globalOffset) {
        this(config,globalOffset,0);
    }

    SceneOptions(JSONObject config,float globalOffset,float globalX) {
        this(config,globalOffset,globalX,0f,0f);
    }

    SceneOptions(JSONObject config,float globalOffset,float globalX,float frameOffsetX,float frameOffsetY) {
        int a=config.optInt("aod",0),l=config.optInt("lock",2),h=config.optInt("home",6);
        sailContinuousAod=config.optBoolean("sail_continuous_aod",false);
        aod=a==-1||a==0||PhotoStyle.supported(a)||a==101?a:0;
        aodBlurRadius=aod==0||aod==1
            ?finite((float)config.optDouble(aod==0?"sail_blur_radius":"frame_blur_radius",aod==0?22:0),0,64,aod==0?22:0)
            :0;
        sailOffset=positionY(config, 0, globalOffset);
        sailX=positionX(config, 0, globalX);
        this.frameOffsetX=positionX(config, aod, frameOffsetX);
        this.frameOffsetY=positionY(config, aod, frameOffsetY);
        lock=l>=0&&l<=6?l:2;
        home=h>=6&&h<=HOME_GAUSSIAN?h:6;
        homeBlurRadius = finite((float) config.optDouble(HOME_BLUR_RADIUS, HOME_BLUR_DEFAULT),
                0, HOME_BLUR_MAX, HOME_BLUR_DEFAULT);
        color=config.optInt("color",0xff264552);
        String name=config.optString("photo","photo");
        photo=name!=null&&name.matches("[A-Za-z0-9._-]+")&&!name.equals(".")&&!name.equals("..")?name:"photo";
        name=config.optString("home_photo",photo);
        homePhoto=name!=null&&name.matches("[A-Za-z0-9._-]+")&&!name.equals(".")&&!name.equals("..")?name:photo;
        followLock=config.optBoolean("home_follow_lock",true);
        framePair=config.optBoolean("frame_pair",true);
        String photoSource=config.optString("photo_source","");
        if(framePair){
            name=config.optString("frame_photo",photo);
            framePhoto=name.matches("[A-Za-z0-9._-]+")&&!name.equals(".")&&!name.equals("..")?name:photo;
        }else{
            name=config.optString("frame_shared","");
            String source=config.optString("frame_shared_source","");
            framePhoto=name.matches("library-crop-[A-Za-z0-9._-]+")
                &&(source.equals(photo)||!source.isEmpty()&&source.equals(photoSource))?name:"";
        }
        name=config.optString("sail_sample","");
        sailSample=name.matches("library-crop-[A-Za-z0-9._-]+")?name:"";
        String source=config.optString("sail_sample_source","");
        sailSquare=config.optBoolean("sail_sample_square");
        boolean original=source.matches("library-source-[A-Za-z0-9._-]+")&&source.equals(photoSource);
        boolean currentCrop=sailSquare&&source.equals(photo)&&photo.matches("library-crop-[A-Za-z0-9._-]+");
        sailOriginal=original||currentCrop?source:"";
        sailCropX=finite((float)config.optDouble("sail_sample_x",.5),0,1,.5f);
        sailCropY=finite((float)config.optDouble("sail_sample_y",.5),0,1,.5f);
        sailCropZoom=finite((float)config.optDouble("sail_sample_zoom",1),1,8,1);
        lockCropX=currentCrop?.5f:finite((float)config.optDouble("photo_x",.5),0,1,.5f);
        lockCropY=currentCrop?.5f:finite((float)config.optDouble("photo_y",.5),0,1,.5f);
        lockCropZoom=currentCrop?1f:finite((float)config.optDouble("photo_zoom",1),1,8,1);
        frameX=finite((float)config.optDouble("frame_x",.5),0,1,.5f);
        frameY=finite((float)config.optDouble("frame_y",.5),0,1,.5f);
        frameSize=finite((float)config.optDouble("frame_size",1),.05f,1,1);
        frameAngle=finite((float)config.optDouble("frame_angle",0),-45,45,0);
    }

    private static JSONObject override(JSONObject config, int style) {
        JSONObject positions = config.optJSONObject(AOD_POSITIONS);
        return positions == null ? null : positions.optJSONObject(Integer.toString(style));
    }

    static boolean hasPositionOverride(JSONObject config, int style) {
        if (!AodPosition.adjustable(style)) return false;
        JSONObject position = override(config, style);
        if (position != null) return position.optBoolean("enabled");
        return style == 0 && config.optBoolean(SAIL_OFFSET_OVERRIDE, config.has(SAIL_OFFSET));
    }

    static float positionX(JSONObject config, int style, float globalX) {
        JSONObject position = override(config, style);
        return AodPosition.clampX(position != null && position.optBoolean("enabled")
                ? (float) position.optDouble("x", globalX) : globalX);
    }

    static float positionY(JSONObject config, int style, float globalY) {
        JSONObject position = override(config, style);
        if (position != null && position.optBoolean("enabled")) {
            return AodPosition.clampOffsetY(style, (float) position.optDouble("y", globalY));
        }
        if (position == null && style == 0 && hasPositionOverride(config, style) && config.has(SAIL_OFFSET)) {
            return AodPosition.legacySailOffset((float) config.optDouble(SAIL_OFFSET));
        }
        return AodPosition.clampOffsetY(style, globalY);
    }

    private static float finite(float v,float min,float max,float fallback){return Float.isNaN(v)||Float.isInfinite(v)?fallback:Math.max(min,Math.min(max,v));}
    static float globalSailY(float offset){return AodPosition.clampOffsetY(0,offset);}
    static float sailX(float offset){return AodPosition.clampX(offset);}
    boolean pairedFrame(){return aod==1&&framePair;}
    boolean customFrame(){return aod==1&&!framePhoto.isEmpty();}
    boolean sail(){return aod==0;}
}
