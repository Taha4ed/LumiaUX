package io.github.taha4ed.lumiaux;

import android.service.wallpaper.WallpaperService;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.SurfaceHolder;
import android.view.MotionEvent;

public final class GlassWallpaper extends WallpaperService {
    @Override public Engine onCreateEngine() { return new LensEngine(); }

    private final class LensEngine extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable refresh = this::draw;
        private GlassScene scene;
        private long start;
        private boolean visible;

        @Override public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            scene = new GlassScene(GlassWallpaper.this);
            scene.prefs.registerOnSharedPreferenceChangeListener(this);
            setTouchEventsEnabled(true);
        }

        @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            if ("revision".equals(key)) {
                scene = new GlassScene(GlassWallpaper.this);
                draw();
            }
        }

        @Override public void onVisibilityChanged(boolean shown) {
            visible = shown;
            start = SystemClock.uptimeMillis();
            draw();
        }

        @Override public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) { draw(); }
        @Override public void onSurfaceRedrawNeeded(SurfaceHolder holder) { draw(); }
        @Override public void onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                start = SystemClock.uptimeMillis();
                draw();
            }
        }

        private void draw() {
            handler.removeCallbacks(refresh);
            SurfaceHolder holder = getSurfaceHolder();
            if (!visible || !holder.getSurface().isValid()) return;
            long elapsed = SystemClock.uptimeMillis() - start;
            float pulse = elapsed < 650 ? (float) Math.sin(Math.PI * elapsed / 650) : 0f;
            Canvas canvas = null;
            try {
                canvas = holder.lockHardwareCanvas();
                if (canvas != null) scene.draw(canvas, pulse, false);
            } catch (IllegalStateException | IllegalArgumentException unavailable) {
                return;
            } finally {
                if (canvas != null) holder.unlockCanvasAndPost(canvas);
            }
            if (elapsed < 650) handler.postDelayed(refresh, 48);
        }

        @Override public void onSurfaceDestroyed(SurfaceHolder holder) {
            handler.removeCallbacks(refresh);
            super.onSurfaceDestroyed(holder);
        }
        @Override public void onDestroy() {
            handler.removeCallbacks(refresh);
            scene.prefs.unregisterOnSharedPreferenceChangeListener(this);
            super.onDestroy();
        }
    }
}
