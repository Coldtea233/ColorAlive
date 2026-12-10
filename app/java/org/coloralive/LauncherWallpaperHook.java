package org.coloralive;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Adds a ColorAlive shortcut only to the launcher's recognized four-action edit bar. */
final class LauncherWallpaperHook {
    private static final String MODULE_PACKAGE = "org.coloralive";
    private static final String EXTRA_LAUNCHER_ENTRY = "org.coloralive.extra.LAUNCHER_LIBRARY";
    private static final String ENTRY_MARKER = "org.coloralive:launcher-wallpaper-entry";
    private static final WeakHashMap<Activity, Watcher> WATCHERS = new WeakHashMap<>();
    private static volatile boolean entryEnabled = true;
    private static boolean installed;

    static void install() {
        if (installed) return;
        installed = true;
        try {
            XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    Application app = (Application) call.thisObject;
                    if (!LauncherPackagePolicy.supports(app.getPackageName())) return;
                    refreshSettings(app);
                    app.getContentResolver().registerContentObserver(LauncherSettingsProvider.URI, false,
                            new ContentObserver(new Handler(Looper.getMainLooper())) {
                                @Override public void onChange(boolean selfChange, Uri uri) {
                                    refreshSettings(app);
                                    refreshObservedActivities();
                                }
                            });
                    app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                        @Override public void onActivityCreated(Activity activity, android.os.Bundle state) {}
                        @Override public void onActivityStarted(Activity activity) {}
                        @Override public void onActivityResumed(Activity activity) { observe(activity); }
                        @Override public void onActivityPaused(Activity activity) { stopObserving(activity); }
                        @Override public void onActivityStopped(Activity activity) {}
                        @Override public void onActivitySaveInstanceState(Activity activity, android.os.Bundle state) {}
                        @Override public void onActivityDestroyed(Activity activity) { stopObserving(activity); }
                    });
                }
            });
        } catch (Throwable error) {
            XposedBridge.log("ColorAlive launcher entry hook unavailable: " + error);
        }
    }

    private static void observe(Activity activity) {
        try {
            View decor = activity.getWindow().getDecorView();
            stopObserving(activity);
            ViewTreeObserver observer = decor.getViewTreeObserver();
            Watcher watcher = new Watcher(decor, new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() {
                    if (entryEnabled) injectIfEditBar(activity, decor);
                    else removeInjected(decor);
                }
            });
            WATCHERS.put(activity, watcher);
            observer.addOnGlobalLayoutListener(watcher.listener);
            injectIfEditBar(activity, decor);
        } catch (Throwable error) {
            XposedBridge.log("ColorAlive launcher view observer unavailable: " + error);
        }
    }

    private static void stopObserving(Activity activity) {
        Watcher watcher = WATCHERS.remove(activity);
        if (watcher == null) return;
        ViewTreeObserver observer = watcher.decor.getViewTreeObserver();
        if (observer.isAlive()) observer.removeOnGlobalLayoutListener(watcher.listener);
    }

    private static void injectIfEditBar(Activity activity, View decor) {
        if (!entryEnabled || activity.isFinishing() || decor.getWidth() <= 0 || decor.getHeight() <= 0) return;
        ViewGroup bar = findEditBar(decor, decor.getWidth(), decor.getHeight());
        if (bar == null || hasEntry(bar)) return;
        try {
            View wallpaperItem = null;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View child = bar.getChildAt(i);
                if (containsCategory(child, 2)) {
                    wallpaperItem = child;
                    break;
                }
            }
            if (wallpaperItem == null) return;
            ViewGroup.LayoutParams base = wallpaperItem.getLayoutParams();
            if (!(base instanceof LinearLayout.LayoutParams)) return;
            LinearLayout.LayoutParams baseParams = (LinearLayout.LayoutParams) base;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, baseParams.height, baseParams.weight > 0f ? baseParams.weight : 1f);
            params.setMargins(baseParams.leftMargin, baseParams.topMargin, baseParams.rightMargin, baseParams.bottomMargin);
            TextView referenceText = findTextView(wallpaperItem);
            ImageView referenceIcon = findImageView(wallpaperItem);
            LinearLayout entry = createEntry(activity, referenceText, referenceIcon);
            int insertAt = (bar.getChildCount() + 1) / 2;
            bar.addView(entry, insertAt, params);
            LinearLayout linearBar = (LinearLayout) bar;
            if (linearBar.getWeightSum() > 0f) linearBar.setWeightSum(linearBar.getWeightSum() + params.weight);
            XposedBridge.log("ColorAlive launcher entry inserted package=" + activity.getPackageName()
                    + " actions=" + bar.getChildCount() + " index=" + insertAt);
        } catch (Throwable error) {
            XposedBridge.log("ColorAlive launcher edit action insertion failed: " + error);
        }
    }

    private static void refreshSettings(Context context) {
        try {
            Bundle state = context.getContentResolver().call(
                    LauncherSettingsProvider.URI, "launcherSettings", null, null);
            if (state != null) {
                entryEnabled = state.getBoolean("enabled", true);
            }
        } catch (Throwable error) {
            XposedBridge.log("ColorAlive launcher settings unavailable: " + error);
        }
    }

    private static void refreshObservedActivities() {
        for (Activity activity : new ArrayList<>(WATCHERS.keySet())) {
            if (activity == null || activity.isFinishing()) continue;
            View decor = activity.getWindow().getDecorView();
            if (entryEnabled) injectIfEditBar(activity, decor);
            else removeInjected(decor);
            decor.requestLayout();
        }
    }

    private static void removeInjected(View view) {
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
            View child = group.getChildAt(i);
            if (ENTRY_MARKER.equals(child.getContentDescription())) {
                if (group instanceof LinearLayout) {
                    LinearLayout linear = (LinearLayout) group;
                    if (linear.getWeightSum() > 0f) {
                        ViewGroup.LayoutParams params = child.getLayoutParams();
                        float weight = params instanceof LinearLayout.LayoutParams
                                ? ((LinearLayout.LayoutParams) params).weight : 1f;
                        linear.setWeightSum(Math.max(0f, linear.getWeightSum() - weight));
                    }
                }
                group.removeViewAt(i);
            } else {
                removeInjected(child);
            }
        }
    }

    private static ViewGroup findEditBar(View view, int screenWidth, int screenHeight) {
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        if (group instanceof LinearLayout && ((LinearLayout) group).getOrientation() == LinearLayout.HORIZONTAL
                && group.getChildCount() >= 4 && group.getWidth() >= screenWidth * .72f
                && isBottomArea(group, screenHeight) && weightedChildren(group)
                && hasAllActions(group)) return group;
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup match = findEditBar(group.getChildAt(i), screenWidth, screenHeight);
            if (match != null) return match;
        }
        return null;
    }

    private static boolean isBottomArea(View view, int screenHeight) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return location[1] + view.getHeight() >= screenHeight * .62f
                && view.getHeight() <= screenHeight * .38f;
    }

    private static boolean weightedChildren(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup.LayoutParams params = group.getChildAt(i).getLayoutParams();
            if (!(params instanceof LinearLayout.LayoutParams)) return false;
            LinearLayout.LayoutParams linear = (LinearLayout.LayoutParams) params;
            if (linear.width != 0 && linear.weight <= 0f) return false;
        }
        return true;
    }

    private static boolean hasAllActions(ViewGroup group) {
        boolean cards = false, wallpaper = false, layout = false, settings = false;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            cards |= containsCategory(child, 0);
            wallpaper |= containsCategory(child, 2);
            layout |= containsCategory(child, 3);
            settings |= containsCategory(child, 1);
        }
        return cards && wallpaper && layout && settings;
    }

    private static boolean containsCategory(View view, int category) {
        if (view instanceof TextView && matches(((TextView) view).getText().toString(), category)) return true;
        CharSequence description = view.getContentDescription();
        if (description != null && matches(description.toString(), category)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsCategory(group.getChildAt(i), category)) return true;
            }
        }
        return false;
    }

    private static boolean matches(String value, int category) {
        String text = value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        switch (category) {
            case 0: return text.contains("卡片") || text.contains("小组件")
                    || text.contains("组件") || text.contains("cards") || text.contains("widgets");
            case 1: return text.contains("设置") || text.contains("settings");
            case 2: return text.contains("壁纸") || text.contains("wallpaper");
            case 3: return text.contains("布局") || text.contains("layout")
                    || text.contains("切换效果") || text.contains("过渡")
                    || text.contains("transition") || text.contains("effect");
            default: return false;
        }
    }

    private static boolean hasEntry(ViewGroup bar) {
        for (int i = 0; i < bar.getChildCount(); i++) {
            if (ENTRY_MARKER.equals(bar.getChildAt(i).getContentDescription())) return true;
        }
        return false;
    }

    private static LinearLayout createEntry(Activity activity, TextView referenceText, ImageView referenceIcon) {
        LinearLayout entry = new LinearLayout(activity);
        entry.setOrientation(LinearLayout.VERTICAL);
        entry.setGravity(Gravity.CENTER);
        entry.setFocusable(true);
        entry.setClickable(true);
        entry.setContentDescription(ENTRY_MARKER);
        entry.setPadding(0, 0, 0, 0);
        if (referenceText != null) {
            entry.setBackground(cloneDrawable(referenceText.getBackground()));
        }

        ImageView icon = new ImageView(activity);
        Drawable drawable = referenceIcon == null ? null : cloneDrawable(referenceIcon.getDrawable());
        if (drawable == null) drawable = activity.getDrawable(android.R.drawable.ic_menu_gallery);
        icon.setImageDrawable(drawable);
        if (referenceIcon != null && referenceIcon.getColorFilter() != null) {
            icon.setColorFilter(referenceIcon.getColorFilter());
        }
        int iconSize = dp(activity, 24);
        entry.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView label = new TextView(activity);
        label.setText("壁纸");
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        if (referenceText != null) {
            label.setTextColor(referenceText.getTextColors());
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, referenceText.getTextSize());
            label.setTypeface(referenceText.getTypeface());
            label.setLetterSpacing(referenceText.getLetterSpacing());
            label.setIncludeFontPadding(referenceText.getIncludeFontPadding());
            label.setTextAlignment(referenceText.getTextAlignment());
        } else {
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        }
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(activity, 4);
        entry.addView(label, labelParams);
        entry.setOnClickListener(view -> openWallpaperLibrary(activity));
        return entry;
    }

    private static void openWallpaperLibrary(Activity activity) {
        try {
            Intent intent = new Intent().setComponent(new ComponentName(
                    MODULE_PACKAGE, MODULE_PACKAGE + ".HomeActivity"))
                    .putExtra(EXTRA_LAUNCHER_ENTRY, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            Context moduleContext = activity.createPackageContext(MODULE_PACKAGE, 0);
            ActivityOptions options = ActivityOptions.makeCustomAnimation(
                    moduleContext, R.anim.launcher_sheet_enter, R.anim.launcher_sheet_exit);
            activity.startActivity(intent, options.toBundle());
        } catch (Throwable error) {
            XposedBridge.log("ColorAlive launcher entry could not open: " + error);
        }
    }

    private static TextView findTextView(View view) {
        if (view instanceof TextView) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView text = findTextView(group.getChildAt(i));
                if (text != null) return text;
            }
        }
        return null;
    }

    private static ImageView findImageView(View view) {
        if (view instanceof ImageView) return (ImageView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ImageView image = findImageView(group.getChildAt(i));
                if (image != null) return image;
            }
        }
        return null;
    }

    private static Drawable cloneDrawable(Drawable drawable) {
        if (drawable == null) return null;
        Drawable.ConstantState state = drawable.getConstantState();
        return state == null ? drawable.mutate() : state.newDrawable().mutate();
    }

    private static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + .5f);
    }

    private static final class Watcher {
        final View decor;
        final ViewTreeObserver.OnGlobalLayoutListener listener;
        Watcher(View decor, ViewTreeObserver.OnGlobalLayoutListener listener) {
            this.decor = decor;
            this.listener = listener;
        }
    }

    private LauncherWallpaperHook() {}
}
