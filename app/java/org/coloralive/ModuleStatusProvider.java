package org.coloralive;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;

public final class ModuleStatusProvider extends ContentProvider {
    private IBinder module;

    @Override public boolean onCreate() { return true; }

    @Override public synchronized Bundle call(String method, String argument, Bundle extras) {
        int caller = Binder.getCallingUid();
        if ("hookStatus".equals(method)) {
            if (caller != Process.myUid()) throw new SecurityException();
            Bundle result = new Bundle();
            result.putBoolean("active", module != null && module.isBinderAlive());
            return result;
        }
        if (!"hookAnnounce".equals(method)) throw new IllegalArgumentException(method);
        String[] packages = getContext().getPackageManager().getPackagesForUid(caller);
        if (packages == null || !java.util.Arrays.asList(packages).contains("com.android.systemui")) {
            throw new SecurityException("SystemUI required");
        }
        IBinder owner = extras == null ? null : extras.getBinder("owner");
        if (owner == null || !owner.isBinderAlive()) throw new IllegalArgumentException("Missing live module");
        module = owner;
        return new Bundle();
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
