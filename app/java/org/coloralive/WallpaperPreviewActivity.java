package org.coloralive;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import org.json.JSONException;
import org.json.JSONObject;

public final class WallpaperPreviewActivity extends Activity {
    private static final String DRAFT = "draft";
    private static final String SCENE = "scene";
    private static final int AOD = 0;
    private static final int HOME = 2;

    private LibraryPreview preview;
    private SceneOptions options;
    private int scene = AOD;
    private float startX;
    private float startY;
    private float swipeThreshold;
    private boolean trackingSwipe;

    static Intent intent(Context context, JSONObject draft) {
        return new Intent(context, WallpaperPreviewActivity.class).putExtra(DRAFT, draft.toString());
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String draft = getIntent().getStringExtra(DRAFT);
        if (draft == null) {
            finish();
            return;
        }
        try {
            options = WallpaperStore.get(this).active().optionsFor(new JSONObject(draft));
        } catch (JSONException error) {
            finish();
            return;
        }
        if (state != null) scene = Math.max(AOD, Math.min(HOME, state.getInt(SCENE, AOD)));
        swipeThreshold = 40 * getResources().getDisplayMetrics().density;
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(attributes);
        getWindow().getDecorView().setBackgroundColor(Color.BLACK);
        preview = new LibraryPreview(this, scene);
        setContentView(preview);
        hideSystemBars();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) hideSystemBars();
    }

    private void hideSystemBars() {
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller == null) return;
        controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsets.Type.systemBars());
    }

    @Override protected void onStart() {
        super.onStart();
        if (preview != null) preview.bind(options, true);
    }

    @Override protected void onStop() {
        trackingSwipe = false;
        if (preview != null) preview.bind(options, false);
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt(SCENE, scene);
        super.onSaveInstanceState(state);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (preview == null) return super.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX();
                startY = event.getY();
                trackingSwipe = true;
                break;
            case MotionEvent.ACTION_UP:
                if (trackingSwipe) step(event.getX() - startX, event.getY() - startY);
                trackingSwipe = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                trackingSwipe = false;
                break;
        }
        return true;
    }

    private void step(float dx, float dy) {
        float forward = Math.abs(dx) > Math.abs(dy) ? dx : -dy;
        if (Math.abs(forward) < swipeThreshold) return;
        int next = Math.max(AOD, Math.min(HOME, scene + (forward > 0 ? 1 : -1)));
        if (next == scene) return;
        scene = next;
        preview.showScene(scene);
    }
}
