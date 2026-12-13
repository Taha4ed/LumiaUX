package io.github.taha4ed.lumiaux;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class GlassSetup extends Activity {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(UiLanguage.localized(base));
    }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private GlassScene scene;
    private View preview;
    private Button apply;
    private Button pick;
    private TextView hint;
    private boolean changed;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        scene = new GlassScene(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        hint = new TextView(this);
        hint.setPadding(26, 24, 26, 24);
        hint.setText(UiLanguage.pick("Choose your original wallpaper image. Tap the preview to add or remove a lens.", "Duvar kâğıdının orijinal görselini seç. Cam alan eklemek veya kaldırmak için önizlemeye dokun."));
        root.addView(hint);
        Rect screen = getWindowManager().getCurrentWindowMetrics().getBounds();
        preview = new View(this) {
            @Override protected void onMeasure(int width, int height) {
                int h = MeasureSpec.getSize(height);
                int w = Math.min(MeasureSpec.getSize(width), h * screen.width() / screen.height());
                setMeasuredDimension(w, w * screen.height() / screen.width());
            }
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                // Render the preview in local coordinates even on hardware-backed view canvases.
                scene.draw(canvas, 0f, true);
            }
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() != MotionEvent.ACTION_UP || scene.photo == null) return true;
                for (PointF center : scene.centers) {
                    if (Math.hypot(e.getX()-center.x*getWidth(), e.getY()-center.y*getHeight()) < scene.diameter*getWidth()/2) {
                        scene.centers.remove(center);
                        invalidate();
                        return true;
                    }
                }
                scene.centers.add(new PointF(e.getX()/getWidth(), e.getY()/getHeight()));
                invalidate();
                return true;
            }
        };
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        SeekBar size = new SeekBar(this);
        size.setMin(60);
        size.setMax(240);
        size.setProgress(Math.round(scene.diameter * 1000));
        size.setContentDescription(UiLanguage.pick("Lens size", "Cam alanların boyutu"));
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                scene.diameter = progress / 1000f;
                preview.invalidate();
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        root.addView(size, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout controls = new LinearLayout(this);
        pick = new Button(this);
        pick.setText(UiLanguage.pick("Choose image", "Görsel seç"));
        pick.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 8));
        apply = new Button(this);
        apply.setText(UiLanguage.pick("Preview", "Önizle"));
        apply.setEnabled(scene.photo != null);
        apply.setOnClickListener(v -> save());
        controls.addView(pick);
        controls.addView(apply);
        root.addView(controls);
        setContentView(root);
    }

    private void busy(boolean working) {
        pick.setEnabled(!working);
        apply.setEnabled(!working && scene.photo != null);
        preview.setEnabled(!working);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 8 || result != RESULT_OK || data == null || data.getData() == null) return;
        busy(true);
        IO.execute(() -> {
            try {
                Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), data.getData()),
                        (decoder, info, source) -> {
                            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                            float scale = Math.min(1f, 2560f / Math.max(w, h));
                            decoder.setTargetSize(Math.max(1, Math.round(w*scale)), Math.max(1, Math.round(h*scale)));
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                runOnUiThread(() -> {
                    scene.photo = bitmap;
                    changed = true;
                    preview.invalidate();
                    busy(false);
                });
            } catch (Exception error) { fail(UiLanguage.pick("Could not read the image.", "Görsel okunamadı.")); }
        });
    }

    private void fail(String message) {
        runOnUiThread(() -> { busy(false); hint.setText(message); });
    }

    private void save() {
        busy(true);
        IO.execute(() -> {
            try {
                if (changed) {
                    AtomicFile file = new AtomicFile(new File(getFilesDir(), "glass-photo.png"));
                    FileOutputStream stream = file.startWrite();
                    try {
                        if (!scene.photo.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new IOException();
                        file.finishWrite(stream);
                    } catch (Exception error) {
                        file.failWrite(stream);
                        throw error;
                    }
                }
                scene.save();
                runOnUiThread(() -> {
                    busy(false);
                    changed = false;
                    if (isDestroyed()) return;
                    Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                    new ComponentName(this, GlassWallpaper.class));
                    try { startActivity(intent); }
                    catch (android.content.ActivityNotFoundException error) {
                        hint.setText(UiLanguage.pick("Select LumiaUX Glass in wallpaper settings.", "Duvar kâğıdı ayarlarından LumiaUX Glass’ı seç."));
                    }
                });
            } catch (Exception error) { fail(UiLanguage.pick("Could not save wallpaper.", "Duvar kâğıdı kaydedilemedi.")); }
        });
    }
}
