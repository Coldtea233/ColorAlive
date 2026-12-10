package org.coloralive;

import org.junit.Test;
import static org.junit.Assert.*;

public final class LauncherPackagePolicyTest {
    @Test public void recognizesColorOsLauncherPackageVariants() {
        assertTrue(LauncherPackagePolicy.supports("com.android.launcher"));
        assertTrue(LauncherPackagePolicy.supports("com.oplus.launcher"));
        assertTrue(LauncherPackagePolicy.supports("com.oppo.launcher"));
        assertTrue(LauncherPackagePolicy.supports("com.coloros.launcher"));
        assertFalse(LauncherPackagePolicy.supports("com.android.systemui"));
        assertFalse(LauncherPackagePolicy.supports(null));
    }

    @Test public void validatesProviderCallerPackageSet() {
        assertTrue(LauncherPackagePolicy.containsLauncher(
                new String[]{"com.example.plugin", "com.oplus.launcher"}));
        assertFalse(LauncherPackagePolicy.containsLauncher(
                new String[]{"com.example.plugin", "com.android.systemui"}));
        assertFalse(LauncherPackagePolicy.containsLauncher(null));
    }
}
