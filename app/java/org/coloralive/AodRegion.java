package org.coloralive;

/** One absolute display-space rectangle. Burn-in movement is already included. */
final class AodRegion {
    final int displayId,screenWidth,screenHeight,left,top,right,bottom;
    private final long revision;
    private final float adjustedX,adjustedY;
    private AodRegion(int displayId,int width,int height,int left,int top,int right,int bottom,long revision,float adjustedX,float adjustedY){
        this.displayId=displayId;screenWidth=width;screenHeight=height;
        this.left=left;this.top=top;this.right=right;this.bottom=bottom;
        this.revision=revision;this.adjustedX=adjustedX;this.adjustedY=adjustedY;
    }
    static AodRegion create(int displayId,int width,int height,int left,int top,int right,int bottom){
        if(displayId<0||width<=0||height<=0||width>32768||height>32768||left<0||top<0||right>width||bottom>height||right<=left||bottom<=top)return null;
        return new AodRegion(displayId,width,height,left,top,right,bottom,-1,Float.NaN,Float.NaN);
    }
    AodRegion adjusted(long revision,float x,float y){
        return new AodRegion(displayId,screenWidth,screenHeight,left,top,right,bottom,revision,x,y);
    }
    AodRegion adjusted(long revision,float y){
        return adjusted(revision,Float.NaN,y);
    }
    float sailX(long expectedRevision,float offset){
        float local=sailX(sceneX(),offset);
        return expectedRevision>=0&&revision==expectedRevision&&Float.isFinite(adjustedX)
                &&Math.abs(adjustedX-local)<.0001f?adjustedX:local;
    }
    float sailY(long expectedRevision,float offset){
        float local=sailY(sceneY(),offset);
        return expectedRevision>=0&&revision==expectedRevision&&Float.isFinite(adjustedY)
                &&Math.abs(adjustedY-local)<.0001f?adjustedY:local;
    }
    static float sailY(float anchor,float offset){
        return AodPosition.resolveY(AodPosition.regionAnchorY(0, anchor), offset);
    }
    static float sailX(float anchor,float offset){
        return offset==0?anchor:Math.max(-.38f,Math.min(.38f,anchor+offset));
    }
    static AodRegion parse(int displayId,int width,int height,String text){
        if(text==null)return null;
        String[] parts=text.split("\\|",-1);if(parts.length!=4)return null;
        try{return create(displayId,width,height,Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));}
        catch(NumberFormatException error){return null;}
    }
    // Preserve the official Rect.centerX()/centerY() integer rounding and GL Y sign.
    float sceneX(){return ((left+right)/2-screenWidth/2f)/screenWidth;}
    float sceneY(){return (screenHeight/2f-(top+bottom)/2)/screenHeight;}
    boolean fits(int display,int width,int height){
        if(display!=displayId||width<=0||height<=0)return false;
        // Allow proportionally scaled surfaces, but reject stale rotation/display snapshots.
        return Math.abs((double)width*screenHeight/((double)height*screenWidth)-1)<.01;
    }
}
