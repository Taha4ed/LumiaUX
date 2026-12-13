package io.github.taha4ed.lumiaux;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.content.res.Configuration;
import com.cosmod.launcherglass.hyperos.CherryRenderer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.widget.*;

final class GlassControls {
    private static final ExecutorService PREVIEWS = Executors.newSingleThreadExecutor();
    private final ImageView[] examples = new ImageView[3];
    private final String[] packages = {"com.android.contacts.activities.TwelveKeyDialer", "com.android.settings", "com.miui.securitymanager"};
    private Spinner mode;
    private CheckBox tint;
    private CheckBox solid, adaptive, frost, cherry;
    private SeekBar bend, spread, relief;
    private LinearLayout strip;
    private SeekBar radius, angle, width, inkAlpha, margin;
    private SeekBar hue, opacity, size, reflect, edgeLight, edgeShadow;
    private volatile int revision;
    private volatile boolean closed;
    private final Runnable render = this::renderPreview;
    private final Activity activity;
    private final SharedPreferences prefs;
    private final LinearLayout panel;

    GlassControls(Activity activity) {
        this.activity = activity;
        prefs = activity.getSharedPreferences("material", 0);
        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(pad, 0, pad, pad);
    }

    void show(Runnable done) {
        mode = new Spinner(activity);
        mode.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Sistem görünümü", "Açık cam", "Koyu cam"}));
        mode.setSelection(prefs.getInt("mode", 0));
        panel.addView(mode);
        solid = new CheckBox(activity);
        solid.setText("Opak cam tabanı");
        solid.setChecked(prefs.getBoolean("solid", true));
        solid.setOnCheckedChangeListener((v, enabled) -> update());
        panel.addView(solid);
        adaptive = new CheckBox(activity);
        adaptive.setText("Katmanlı ikonlar · deneysel");
        adaptive.setChecked(prefs.getBoolean("adaptive", false));
        panel.addView(adaptive);
        frost = new CheckBox(activity);
        frost.setText("Kristal · yumuşak beyaz kenar");
        frost.setChecked(prefs.getBoolean("frost", false));
        frost.setOnCheckedChangeListener((v, enabled) -> update());
        panel.addView(frost);
        tint = new CheckBox(activity);
        tint.setText("Renkli cam ve logo");
        tint.setChecked(prefs.getBoolean("tint", false));
        panel.addView(tint);
        hue = slider("Renk tonu", "°", 0, 359, prefs.getInt("hue", 210));
        hue.setEnabled(tint.isChecked());
        tint.setOnCheckedChangeListener((v, enabled) -> {
            hue.setEnabled(enabled);
            update();
        });
        opacity = slider("Cam opaklığı", "%", 8, 90, prefs.getInt("opacity", 32));
        size = slider("Logo boyutu", " px", 130, 204, prefs.getInt("size", 180));
        reflect = slider("Yansıma", "%", 0, 100, prefs.getInt("reflect", 70));
        edgeLight = slider("Kenar aydınlığı", "%", 0, 100, prefs.getInt("edgeLight", 30));
        edgeShadow = slider("Kenar gölgesi", "%", 0, 100, prefs.getInt("edgeShadow", 15));
        margin = slider("İkon dış boşluğu", " px", 0, 22, prefs.getInt("margin", 0));
        radius = slider("Köşe yarıçapı", " px", 24, 121, prefs.getInt("radius", 65));
        angle = slider("Işık yönü", "°", 0, 358, prefs.getInt("angle", 0));
        width = slider("Kenar genişliği", " px", 2, 64, prefs.getInt("width", 11));
        inkAlpha = slider("Logo opaklığı", "%", 45, 100, prefs.getInt("inkAlpha", 100));
        LinearLayout styles = new LinearLayout(activity);
        String[] names = {"Buz", "Gece", "İnci"};
        for (int i=0; i<names.length; i++) {
            int index=i;
            Button b=new Button(activity);
            b.setText(names[i]);
            b.setAllCaps(false);
            b.setOnClickListener(v -> preset(index));
            styles.addView(b, new LinearLayout.LayoutParams(0,-2,1));
        }
        panel.addView(styles,0);
        Button crystal = new Button(activity);
        crystal.setText("Kristal cam");
        crystal.setAllCaps(false);
        crystal.setOnClickListener(v -> preset(3));
        panel.addView(crystal, 0);
        cherry = new CheckBox(activity);
        cherry.setText("LumiaUX · canlı kırılma");
        cherry.setChecked(prefs.getBoolean("cherry", false));
        cherry.setOnCheckedChangeListener((v,on) -> update());
        panel.addView(cherry, 0);
        relief = slider("Cam derinliği", "%", 0, 100, prefs.getInt("relief",0));
        bend = slider("Kırılma", "%", 0, 100, prefs.getInt("bend",72));
        spread = slider("Renk ayrışması", "%", 0, 100, prefs.getInt("spread",25));
        TextView note = new TextView(activity);
        note.setText("Ana ekranda kırılma için Seçenekler → Cam duvar kâğıdını ayarla. Mercekleri ikonların altına yerleştir.");
        panel.addView(note,0);
        Button original = new Button(activity);
        original.setText("LumiaUX · Saf cam");
        original.setAllCaps(false);
        original.setOnClickListener(v -> preset(4));
        panel.addView(original,0);
        Button liquid = new Button(activity);
        liquid.setText("Sıvı cam · derinlik ve yansıma");
        liquid.setAllCaps(false);
        liquid.setOnClickListener(v -> preset(5));
        panel.addView(liquid,0);
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        strip = new LinearLayout(activity) {
            final CherryLens lens = new CherryLens(activity);
            Bitmap backdrop;
            @Override protected void dispatchDraw(Canvas canvas) {
                int w=getWidth(), h=getHeight();
                if (w>0 && h>0) {
                    if (backdrop==null || backdrop.getWidth()!=w || backdrop.getHeight()!=h) {
                        backdrop=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                        Paint p=new Paint();
                        p.setShader(new LinearGradient(0,h,w,h*.1f,
                            new int[]{0xff243758,0xff84bcd6,0xffe0b49c,0xff484069},null,Shader.TileMode.CLAMP));
                        Canvas c=new Canvas(backdrop);
                        c.drawPaint(p);
                        p.setShader(null);
                        p.setColor(0x57ffffff);
                        p.setStrokeWidth(h*.09f);
                        c.drawLine(0,h*.78f,w,h*.19f,p);
                    }
                    canvas.drawBitmap(backdrop,0,0,null);
                    int pad=examples[0].getPaddingLeft();
                    float d=(Math.min(w/3,h)-2*pad)*(242-2*margin.getProgress())/256f;
                    if (cherry.isChecked() && lens.prepare(canvas,backdrop,d,radius.getProgress()/242f,
                            bend.getProgress(),spread.getProgress(),reflect.getProgress(),relief.getProgress(),0))
                        for (ImageView icon:examples) lens.draw(canvas,icon.getX()+icon.getWidth()*.5f,h*.5f,1,0,0);
                }
                super.dispatchDraw(canvas);
            }
        };
        int unit = Math.round(activity.getResources().getDisplayMetrics().density * 8);
        for (int i = 0; i < examples.length; i++) {
            examples[i] = new ImageView(activity);
            examples[i].setPadding(unit, unit, unit, unit);
            strip.addView(examples[i], new LinearLayout.LayoutParams(0, unit*12, 1));
        }
        layout.addView(strip);
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { update(); }
        });
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(panel);
        layout.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
        new AlertDialog.Builder(activity).setTitle("Liquid Glass").setView(layout)
                .setOnDismissListener(dialog -> {
                    closed = true;
                    panel.removeCallbacks(render);
                })
                .setNegativeButton("Vazgeç", null)
                .setNeutralButton("Sıfırla", (d,i) -> {
                    prefs.edit().clear().apply();
                    done.run();
                })
                .setPositiveButton("Kaydet", (d,i) -> {
                    prefs.edit().putInt("mode", mode.getSelectedItemPosition()).putBoolean("tint", tint.isChecked())
                            .putInt("hue", hue.getProgress()).putInt("opacity", opacity.getProgress())
                            .putInt("size", size.getProgress()).putInt("reflect", reflect.getProgress())
                            .putInt("edgeLight", edgeLight.getProgress())
                            .putInt("relief",relief.getProgress()).putBoolean("cherry",cherry.isChecked()).putInt("bend",bend.getProgress()).putInt("spread",spread.getProgress())
                            .putBoolean("frost", frost.isChecked()).putBoolean("adaptive", adaptive.isChecked())
                            .putInt("margin", margin.getProgress()).putInt("radius", radius.getProgress()).putInt("angle", angle.getProgress())
                            .putInt("width", width.getProgress()).putInt("inkAlpha", inkAlpha.getProgress())
                            .putBoolean("solid", solid.isChecked())
                            .putInt("edgeShadow", edgeShadow.getProgress()).apply();
                    done.run();
                }).show();
        update();
    }

    private void preset(int i) {
        relief.setProgress(i==5 ? 86 : 0);
        cherry.setChecked(i == 4 || i == 5);
        frost.setChecked(i == 3);
        if (i == 5) {
            mode.setSelection(1); solid.setChecked(false); adaptive.setChecked(false);
            tint.setChecked(false); margin.setProgress(0); opacity.setProgress(10);
            size.setProgress(157); reflect.setProgress(79); edgeLight.setProgress(88);
            edgeShadow.setProgress(28); width.setProgress(24); radius.setProgress(72);
            inkAlpha.setProgress(96); angle.setProgress(0);
            bend.setProgress(84); spread.setProgress(36); update(); return;
        }
        if (i == 4) {
            mode.setSelection(1); solid.setChecked(false); adaptive.setChecked(false);
            tint.setChecked(false); margin.setProgress(0); opacity.setProgress(8);
            size.setProgress(160); reflect.setProgress(76); edgeLight.setProgress(24);
            edgeShadow.setProgress(6); width.setProgress(7); radius.setProgress(72);
            inkAlpha.setProgress(100); angle.setProgress(0);
            bend.setProgress(72); spread.setProgress(25); update(); return;
        }
        if (i == 3) {
            mode.setSelection(1);
            tint.setChecked(false);
            solid.setChecked(false);
            adaptive.setChecked(false);
            margin.setProgress(0);
            opacity.setProgress(13);
            size.setProgress(155);
            reflect.setProgress(82);
            edgeLight.setProgress(94);
            edgeShadow.setProgress(0);
            width.setProgress(50);
            angle.setProgress(0);
            radius.setProgress(72);
            inkAlpha.setProgress(96);
            update();
            return;
        }
        mode.setSelection(i == 1 ? 2 : 1);
        tint.setChecked(i != 2);
        solid.setChecked(i == 1);
        hue.setProgress(i == 0 ? 197 : 249);
        opacity.setProgress(i == 0 ? 46 : i == 1 ? 75 : 64);
        size.setProgress(i == 2 ? 154 : 166);
        reflect.setProgress(i == 2 ? 32 : 68);
        edgeLight.setProgress(i == 1 ? 56 : 42);
        edgeShadow.setProgress(i == 1 ? 12 : 24);
        width.setProgress(i == 0 ? 9 : 15);
        angle.setProgress(i == 1 ? 305 : 0);
        radius.setProgress(i == 2 ? 92 : 68);
        inkAlpha.setProgress(i == 2 ? 89 : 100);
        update();
    }

    private void update() {
        if (closed || edgeShadow == null) return;
        revision++;
        panel.removeCallbacks(render);
        panel.postDelayed(render, 45);
    }

    private void renderPreview() {
        int request = revision;
        strip.invalidate();
        Bundle draft = new Bundle();
        draft.putInt("margin", margin.getProgress());
        draft.putInt("radius", radius.getProgress());
        draft.putInt("angle", angle.getProgress());
        draft.putInt("width", width.getProgress());
        draft.putInt("inkAlpha", inkAlpha.getProgress());
        draft.putBoolean("tint", tint.isChecked());
        draft.putInt("relief",relief.getProgress());
        draft.putBoolean("cherry",cherry.isChecked());
        draft.putBoolean("frost", frost.isChecked());
        draft.putBoolean("solid", solid.isChecked());
        draft.putInt("hue", hue.getProgress());
        draft.putInt("opacity", opacity.getProgress());
        draft.putInt("size", size.getProgress());
        draft.putInt("reflect", reflect.getProgress());
        draft.putInt("edgeLight", edgeLight.getProgress());
        draft.putInt("edgeShadow", edgeShadow.getProgress());
        int position = mode.getSelectedItemPosition();
        boolean systemDark = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = position == 0 ? systemDark : position == 2;
        PREVIEWS.execute(() -> {
            Bitmap[] tiles = new Bitmap[examples.length];
            for (int i = 0; i < tiles.length; i++) {
                if (closed || revision != request) return;
                tiles[i] = CherryRenderer.preview(activity.getApplicationContext(), draft, dark, packages[i]);
            }
            activity.runOnUiThread(() -> {
                if (closed || activity.isDestroyed() || revision != request) return;
                for (int i = 0; i < tiles.length; i++) examples[i].setImageBitmap(tiles[i]);
            });
        });
    }

    private SeekBar slider(String label, String suffix, int min, int max, int initial) {
        TextView description = new TextView(activity);
        description.setTextSize(16);
        panel.addView(description);
        SeekBar bar = new SeekBar(activity);
        bar.setMin(min);
        bar.setMax(max);
        bar.setContentDescription(label);
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar view, int value, boolean user) {
                description.setText(label + "  " + value + suffix);
                if (user) update();
                if (max == 359) description.setTextColor(Color.HSVToColor(new float[]{value, .53f, 1f}));
            }
            public void onStartTrackingTouch(SeekBar view) {}
            public void onStopTrackingTouch(SeekBar view) {}
        };
        bar.setOnSeekBarChangeListener(listener);
        bar.setProgress(initial);
        listener.onProgressChanged(bar,initial,false);
        panel.addView(bar, new LinearLayout.LayoutParams(-1, Math.round(48*activity.getResources().getDisplayMetrics().density)));
        return bar;
    }
}
