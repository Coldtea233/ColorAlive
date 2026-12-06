package org.coloralive;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/** Resolve the actual lock wallpaper, including a lock screen that follows home. */
final class AppliedWallpaper {
    static WallpaperInfo lock(WallpaperManager manager){
        WallpaperInfo info=Build.VERSION.SDK_INT>=34
                ?manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK):manager.getWallpaperInfo();
        if(info==null&&manager.getWallpaperId(WallpaperManager.FLAG_LOCK)<0)info=manager.getWallpaperInfo();
        return info;
    }

    static boolean supported(WallpaperInfo info){
        if(info==null)return false;
        ComponentName component=info.getComponent();
        if(!"org.coloralive".equals(component.getPackageName()))return false;
        return CleanWallpaper.class.getName().equals(component.getClassName())
                || StandardWallpaper.class.getName().equals(component.getClassName());
    }

    static boolean supportsAmbient(WallpaperInfo info){
        return supported(info)&&CleanWallpaper.class.getName().equals(info.getServiceName());
    }

    static ComponentName pickerComponent(Context context){
        boolean ambientAllowed=context.checkSelfPermission("android.permission.AMBIENT_WALLPAPER")
                ==PackageManager.PERMISSION_GRANTED;
        return new ComponentName(context,ambientAllowed?CleanWallpaper.class:StandardWallpaper.class);
    }
}
