package org.coloralive;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

/** Read-only bridge for the scoped launcher hook. */
public final class LauncherSettingsProvider extends ContentProvider {
    public static final Uri URI = Uri.parse("content://org.coloralive.launcher.settings");
    private static final String PREFS = "appearance";
    public static final String WALLPAPER_BUTTON_KEY = "launcher_wallpaper_button";

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String argument, Bundle extras) {
        if (!"launcherSettings".equals(method)) {
            throw new IllegalArgumentException("Unsupported method");
        }
        int caller = Binder.getCallingUid();
        String[] packages = getContext().getPackageManager().getPackagesForUid(caller);
        if (!LauncherPackagePolicy.containsLauncher(packages)) {
            throw new SecurityException("Launcher required");
        }
        android.content.SharedPreferences preferences = getContext().getSharedPreferences(PREFS, 0);
        Bundle result = new Bundle();
        result.putBoolean("enabled", preferences.getBoolean(WALLPAPER_BUTTON_KEY, true));
        return result;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        throw new UnsupportedOperationException();
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
