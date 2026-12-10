package org.coloralive;

final class LauncherPackagePolicy {
    private static final String[] LAUNCHERS = {
            "com.android.launcher",
            "com.oplus.launcher",
            "com.oppo.launcher",
            "com.coloros.launcher"
    };

    static boolean supports(String packageName) {
        if (packageName == null) return false;
        for (String launcher : LAUNCHERS) {
            if (launcher.equals(packageName)) return true;
        }
        return false;
    }

    static boolean containsLauncher(String[] packages) {
        if (packages == null) return false;
        for (String packageName : packages) {
            if (supports(packageName)) return true;
        }
        return false;
    }

    private LauncherPackagePolicy() {}
}
