package io.github.taha4ed.lumiaux;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import java.io.File;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONException;

final class GlassScene {
    static final String SETTINGS = "glass_scene";
    final ArrayList<PointF> centers = new ArrayList<>();
    final SharedPreferences prefs;
    Bitmap photo;
    float diameter;
    private final SharedPreferences material;
    private final CherryLens lens;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path clip = new Path();
    private final Matrix transform = new Matrix();
    private final RectF box = new RectF();

    GlassScene(Context context) {
        lens = new CherryLens(context);
        material = context.getSharedPreferences("material", Context.MODE_PRIVATE);
        prefs = context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);
        diameter = prefs.getFloat("diameter", .154f);
        String saved = prefs.getString("points", null);
        if (saved != null) {
            try {
                JSONArray values = new JSONArray(saved);
                for (int i = 0; i + 1 < values.length(); i += 2) {
                    centers.add(new PointF((float) values.getDouble(i), (float) values.getDouble(i + 1)));
                }
            } catch (JSONException ignored) { centers.clear(); }
        } else {
            // Relative centers from the supplied 600 x 1240 home screen.
            int[] layout = {15, 3, 3, 15, 15, 1, 15};
            int[] rows = {158, 311, 464, 617, 771, 924, 1110};
            for (int row = 0; row < rows.length; row++) {
                for (int col = 0; col < 4; col++) {
                    if ((layout[row] & (1 << col)) != 0) {
                        centers.add(new PointF((88 + 141 * col) / 600f, rows[row] / 1240f));
                    }
                }
            }
        }
        File file = new File(context.getFilesDir(), "glass-photo.png");
        if (file.isFile()) photo = BitmapFactory.decodeFile(file.getPath());
    }

    void save() throws JSONException {
        JSONArray values = new JSONArray();
        for (PointF center : centers) values.put(center.x).put(center.y);
        prefs.edit().putString("points", values.toString()).putFloat("diameter", diameter)
                .putLong("revision", System.currentTimeMillis()).apply();
    }

    void draw(Canvas canvas, float pulse, boolean edit) {
        canvas.drawColor(0xff101520);
        if (photo == null) return;
        float w = canvas.getWidth(), h = canvas.getHeight();
        float scale = Math.max(w / photo.getWidth(), h / photo.getHeight());
        transform.setScale(scale, scale);
        transform.postTranslate((w - photo.getWidth() * scale) / 2, (h - photo.getHeight() * scale) / 2);
        canvas.drawBitmap(photo, transform, paint);
        float radius = w * diameter / 2;
        float strength = material.getInt("reflect", 70) / 100f;
        boolean gpu = material.getBoolean("cherry",false) && lens.prepare(canvas, photo,
                radius*2, material.getInt("radius",72)/242f, material.getInt("bend",72),
                material.getInt("spread",25), material.getInt("reflect",70), material.getInt("relief",0), pulse);
        float ox = (w-photo.getWidth()*scale)*.5f, oy = (h-photo.getHeight()*scale)*.5f;
        for (PointF center : centers) {
            float x = center.x * w, y = center.y * h;
            if (gpu) {
                lens.draw(canvas,x,y,scale,ox,oy);
            } else {
            // Draw a magnified rim, then converge to the unmodified center.
            for (int band = 0; band <= 12; band++) {
                float t = 1f - band / 12f;
                float zoom = 1f + (.39f + pulse * .16f) * (1f - (float) Math.sqrt(1f - t*t));
                float r = radius * (.68f + .32f * t);
                float curve = radius * (.22f + .08f * t);
                box.set(x - r, y - r, x + r, y + r);
                clip.rewind();
                clip.addRoundRect(box, curve, curve, Path.Direction.CW);
                int checkpoint = canvas.save();
                canvas.clipPath(clip);
                canvas.scale(zoom, zoom, x, y);
                canvas.drawBitmap(photo, transform, paint);
                canvas.restoreToCount(checkpoint);
            }
            if (strength > 0) {
                int checkpoint = canvas.save();
                clip.rewind();
                box.set(x-radius, y-radius, x+radius, y+radius);
                clip.addRoundRect(box, radius*.42f, radius*.42f, Path.Direction.CW);
                canvas.clipPath(clip);
                canvas.clipRect(x-radius, y-radius, x+radius, y-radius*.28f + pulse*radius*.16f);
                // Mirror the photograph immediately below this lens into its upper arc.
                canvas.scale(1f, -.64f, x, y);
                paint.setAlpha(Math.round(148 * strength));
                canvas.drawBitmap(photo, transform, paint);
                paint.setAlpha(255);
                canvas.restoreToCount(checkpoint);
            }
            }
            if (edit) {
                paint.setColor(0xe0ffffff);
                paint.setStrokeWidth(2f);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(x-radius, y-radius, x+radius, y+radius, radius*.3f, radius*.3f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
            }
        }
    }
}
