package org.coloralive;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;

final class LibraryPreview extends TextureView implements TextureView.SurfaceTextureListener {
    private RenderLoop renderer;
    private Surface surface;
    private SceneOptions options;
    private int mode;
    private boolean started;

    LibraryPreview(Context context, int mode) {
        super(context);
        this.mode = mode;
        setSurfaceTextureListener(this);
    }

    void bind(SceneOptions options, boolean started) {
        boolean changed = this.options != options;
        this.options = options;
        this.started = started;
        if (!started) stop();
        else if (renderer != null && changed) renderer.preview(options);
        else if (renderer == null && isAvailable()) onSurfaceTextureAvailable(getSurfaceTexture(),getWidth(),getHeight());
    }

    void stop() {
        if (renderer != null) { renderer.close(); renderer = null; }
        if (surface != null) { surface.release(); surface = null; }
    }

    void showScene(int mode) {
        if (this.mode == mode) return;
        this.mode = mode;
        if (renderer != null) renderer.mode(mode);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        if (!started || renderer != null) return;
        surface = new Surface(texture);
        renderer = new RenderLoop(getContext(), true);
        renderer.preview(options);
        renderer.mode(mode, false);
        renderer.attach(surface, width, height);
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int width, int height) {
        if (renderer != null) renderer.attach(surface, width, height);
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { stop(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t) {}
}
