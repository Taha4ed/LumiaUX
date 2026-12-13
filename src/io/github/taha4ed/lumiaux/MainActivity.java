package io.github.taha4ed.lumiaux;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.Collator;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.cosmod.launcherglass.hyperos.CherryRenderer;

public final class MainActivity extends Activity {
    private static final int PICK_IMAGE = 11;
    private static final int EXPORT_THEME = 12;
    private static final int EXPORT_PRESET = 13;
    private static final int TEXT = Color.rgb(239, 242, 251);
    private static final int SECONDARY = Color.rgb(180, 190, 210);
    private static final int ACCENT = Color.rgb(188, 208, 255);
    private static final int SURFACE = Color.rgb(31, 38, 53);
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final List<App> apps = new ArrayList<>();
    private final List<App> filtered = new ArrayList<>();
    private IconStore store;
    private NativeTheme nativeTheme;
    private TextView status;
    private TextView launcher;
    private EditText search;
    private AppsAdapter adapter;
    private String imageTarget;
    private int pendingJobs;
    private Button restart;
    private int exportStyle;
    private long paletteEvent;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new IconStore(this);
        nativeTheme = new NativeTheme(this);
        if (saved != null) imageTarget = saved.getString("imageTarget");
        if (saved != null) exportStyle = saved.getInt("exportStyle");
        createScreen();
        runTask("Uygulamalar yükleniyor…", () -> {
            List<App> loaded = installedApps();
            String version = nativeTheme.launcherVersion();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                apps.clear();
                apps.addAll(loaded);
                launcher.setText(version);
                filter();
            });
            return loaded.size() + " uygulama · " + store.all().size() + " özel ikon";
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("imageTarget", imageTarget);
        state.putInt("exportStyle", exportStyle);
    }

    @Override protected void onResume() {
        super.onResume();
        long latest = getSharedPreferences(PaletteReceiver.PREFS, MODE_PRIVATE).getLong("last_event", 0);
        if (latest > paletteEvent && pendingJobs == 0) {
            status.setText("LSPosed palet değişikliğini algıladı. İkonları güncellemek için stili yeniden uygula.");
        }
        paletteEvent = latest;
    }

    private void createScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(15), dp(18), 0);
        TextView title = text("LumiaUX", 28, TEXT);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);
        launcher = text("Launcher sürümü okunuyor…", 13, SECONDARY);
        launcher.setPadding(0, dp(4), 0, dp(10));
        root.addView(launcher);

        LinearLayout buttons = new LinearLayout(this);
        Button theme = button("Tüm ikonları temala", true);
        Button options = button("Seçenekler", false);
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(0, dp(48), 1);
        first.rightMargin = dp(8);
        buttons.addView(theme, first);
        buttons.addView(options, new LinearLayout.LayoutParams(0, dp(48), 1));
        theme.setOnClickListener(v -> { if (pendingJobs == 0) showPresets(false); });
        options.setOnClickListener(v -> showOptions());
        root.addView(buttons);
        restart = button("System Launcher’ı yeniden başlat", false);
        restart.setOnClickListener(v -> restartLauncher());
        LinearLayout.LayoutParams restartLayout = new LinearLayout.LayoutParams(-1, -2);
        restartLayout.topMargin = dp(8);
        restart.setMinimumHeight(dp(48));
        root.addView(restart, restartLayout);

        status = text("", 14, SECONDARY);
        status.setPadding(0, dp(9), 0, dp(8));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);

        search = new EditText(this);
        search.setHint("Uygulama ara");
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setPadding(dp(12), 0, dp(12), 0);
        search.setBackground(round(SURFACE, 14));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { filter(); }
            @Override public void afterTextChanged(Editable e) {}
        });
        root.addView(search, new LinearLayout.LayoutParams(-1, dp(48)));

        ListView list = new ListView(this);
        list.setDividerHeight(1);
        list.setClipToPadding(false);
        list.setPadding(0, dp(8), 0, dp(10));
        list.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        adapter = new AppsAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (pendingJobs == 0) editIcon(filtered.get(position));
        });
        root.addView(list);
        root.setFocusableInTouchMode(true);
        setContentView(root);
        root.requestFocus();
    }

    private List<App> installedApps() {
        PackageManager pm = getPackageManager();
        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String, App> unique = new LinkedHashMap<>();
        for (ResolveInfo item : pm.queryIntentActivities(launch, 0)) {
            if (item.activityInfo == null || !IconStore.validPackage(item.activityInfo.packageName)) continue;
            String pkg = item.activityInfo.packageName;
            CharSequence label = item.loadLabel(pm);
            unique.putIfAbsent(pkg, new App(pkg, label == null ? pkg : label.toString(), item));
        }
        Collator sort = Collator.getInstance(Locale.getDefault());
        List<App> result = new ArrayList<>(unique.values());
        result.sort((first, second) -> sort.compare(first.label, second.label));
        return result;
    }

    private void filter() {
        String query = search.getText().toString().trim();
        String folded = query.toLowerCase(Locale.getDefault());
        String packageQuery = query.toLowerCase(Locale.ROOT);
        filtered.clear();
        for (App app : apps) {
            if (app.label.toLowerCase(Locale.getDefault()).contains(folded)
                    || app.pkg.toLowerCase(Locale.ROOT).contains(packageQuery)) filtered.add(app);
        }
        adapter.notifyDataSetChanged();
    }

    private void editIcon(App app) {
        String[] actions = store.has(app.pkg)
                ? new String[]{"Galeriden resim seç", "Özel ikonu kaldır"}
                : new String[]{"Galeriden resim seç"};
        new AlertDialog.Builder(this).setTitle(app.label).setItems(actions, (dialog, index) -> {
            if (index == 0) {
                imageTarget = app.pkg;
                pickDocument(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("image/*"), PICK_IMAGE);
            } else {
                runTask("İkon kaldırılıyor…", () -> {
                    store.remove(app.pkg);
                    return app.label + " seçimi kaldırıldı. Değişiklik için temayı uygula.";
                });
            }
        }).show();
    }

    private void showOptions() {
        if (pendingJobs != 0) return;
        String[] choices = {"Tüm uygulamaları MTZ’ye aktar", "Kurulu ikon paketinden al", "Seçili özel ikonları uygula",
                "Özel ikonları MTZ’ye aktar", "Xiaomi Temalar’ı aç", "Ana ekranı yenile", "Özgün temayı geri yükle", "Cam duvar kâğıdını ayarla"};
        new AlertDialog.Builder(this).setTitle("İkon ve tema işlemleri").setItems(choices, (dialog, index) -> {
            switch (index) {
                case 0: showPresets(true); break;
                case 1: showPacks(); break;
                case 2: runTask("Özel ikonlar uygulanıyor…", () -> {
                    Map<String, File> selected = store.all();
                    return nativeTheme.apply(archiveIcons(selected), selected.size());
                }); break;
                case 3: pickExport(); break;
                case 4: openThemes(); break;
                case 5: restartLauncher(); break;
                case 7: startActivity(new Intent(this, GlassSetup.class)); break;
                case 6: runTask("Özgün tema geri yükleniyor…", nativeTheme::restore); break;
                default: break;
            }
        }).show();
    }

    private void restartLauncher() {
        if (pendingJobs != 0) return;
        runTask("System Launcher yeniden başlatılıyor…", () -> {
            nativeTheme.restartLauncher();
            return "System Launcher yeniden başlatıldı.";
        });
    }

    private void showPacks() {
        Map<String, String> packs = IconPack.available(getPackageManager());
        if (packs.isEmpty()) {
            status.setText("appfilter.xml destekli kurulu ikon paketi bulunamadı.");
            return;
        }
        String[] packages = packs.keySet().toArray(new String[0]);
        String[] titles = Arrays.stream(packages).map(packs::get).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("İkon paketi seç").setItems(titles, (dialog, index) -> {
            List<App> targets = new ArrayList<>(apps);
            runTask("İkon paketi hazırlanıyor…", () -> {
                IconPack pack = new IconPack(getPackageManager(), packages[index]);
                int updated = 0;
                for (App app : targets) {
                    if (store.has(app.pkg)) continue;
                    Drawable icon = pack.icon(app.pkg, app.info.activityInfo.name);
                    if (icon == null) continue;
                    store.saveDrawable(app.pkg, icon, false);
                    updated++;
                }
                return updated + " yeni ikon alındı. Değişiklik için temayı uygula.";
            });
        }).show();
    }

    private void showPresets(boolean export) {
        if (apps.isEmpty()) { status.setText("Başlatılabilir uygulama bulunamadı."); return; }
        new AlertDialog.Builder(this).setTitle("Tüm uygulamalar için stil")
                .setNeutralButton("Camı özelleştir", (dialog, which) -> new GlassControls(this).show(() -> showPresets(export)))
                .setItems(new String[]{"Monet", "Flux esintili", "Liquid Glass"}, (dialog, index) -> {
                    if (export) {
                        exportStyle = index;
                        pickDocument(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,
                                        "LumiaUX-" + new String[]{"Monet", "Flux", "LiquidGlass"}[index] + ".mtz"), EXPORT_PRESET);
                    } else {
                        runTask("Tüm uygulamaların ikonları hazırlanıyor…", () -> generatePreset(index, null));
                    }
                }).show();
    }

    private String generatePreset(int style, Uri destination) throws Exception {
        List<App> targets = installedApps();
        if (targets.isEmpty()) throw new IOException("Başlatılabilir uygulama bulunamadı.");
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (style == 2) {
            int mode = getSharedPreferences("material", MODE_PRIVATE).getInt("mode", 0);
            if (mode != 0) dark = mode == 2;
        }
        CherryRenderer.resetPalette();
        File staging = Files.createTempDirectory(getCacheDir().toPath(), "cherry-icons-").toFile();
        try {
            Map<String, File> images = new LinkedHashMap<>();
            PackageManager pm = getPackageManager();
            File layers = new File(staging, "layers");
            boolean adaptive = getSharedPreferences("material", MODE_PRIVATE).getBoolean("adaptive", false);
            boolean solid = getSharedPreferences("material", MODE_PRIVATE).getBoolean("solid", true);
            if (style == 2 && !layers.mkdir()) throw new IOException("Katman dizini oluşturulamadı.");
            int fallbackCount = 0;
            for (App app : targets) {
                Bitmap icon;
                try {
                    Drawable original = app.info.loadIcon(pm);
                    if (original == null) throw new IllegalArgumentException("Eksik ikon");
                    icon = CherryRenderer.render(this, original, app.label, style, dark, app.pkg);
                } catch (RuntimeException invalidDrawable) {
                    icon = CherryRenderer.initial(this, app.label, style, dark);
                    fallbackCount++;
                }
                File file = new File(staging, app.pkg + ".png");
                writePresetIcon(icon,file,style,layers,adaptive,solid,images.isEmpty());
                images.put(app.pkg, file);
            }
            Map<String, File> entries = archiveIcons(images);
            // Xiaomi exposes Phone and People as distinct launcher components in one APK.
            String phone = "com.android.contacts.activities.TwelveKeyDialer";
            if (style == 2 && entries.containsKey(phone) && images.containsKey("com.android.contacts")) {
                File handset = new File(staging,phone+".png");
                Bitmap glyph = CherryRenderer.render(this,null,"Telefon",style,dark,phone);
                writePresetIcon(glyph,handset,style,layers,adaptive,solid,false);
                entries.put(phone,handset);
            }
            String result = destination == null ? nativeTheme.apply(entries, images.size())
                    : export(destination, entries);
            return fallbackCount == 0 ? result : result + " " + fallbackCount + " ikon için baş harf kullanıldı.";
        } finally {
            File[] layerFiles = new File(staging, "layers").listFiles();
            if (layerFiles != null) for (File layer : layerFiles) layer.delete();
            File[] files = staging.listFiles();
            if (files != null) for (File file : files) file.delete();
            staging.delete();
        }
    }

    private static void writePresetIcon(Bitmap icon, File file, int style, File layers,
                                        boolean adaptive, boolean solid, boolean first) throws IOException {
        try {
            if (style == 2) {
                Bitmap plate = CherryRenderer.plate();
                if (adaptive && first) writeAdaptiveLayer(new File(layers, "plate.png"), plate, solid);
                if (adaptive) writeAdaptiveLayer(new File(layers, file.getName()), icon, false);
                android.graphics.Paint behind = new android.graphics.Paint();
                behind.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OVER));
                android.graphics.Canvas composite = new android.graphics.Canvas(icon);
                composite.drawBitmap(plate, 0f, 0f, behind);
                // Give the transition texture an almost transparent, uniform boundary.
                if (solid) {
                    behind.setColor((plate.getPixel(128, 128) & 0x00ffffff) | 0x08000000);
                    composite.drawPaint(behind);
                }
            }
            writeBitmap(file, icon);
        } finally {
            icon.recycle();
        }
    }

    private static void writeAdaptiveLayer(File file, Bitmap artwork, boolean opaqueBackground) throws IOException {
        // The 72dp visible viewport is centered in a 108dp adaptive layer.
        // Flat PNGs already occupy the final viewport and stay at full size.
        int side = artwork.getWidth();
        float inset = side / 6f;
        Bitmap layer = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        try {
            // The flight surface can temporarily expose the adaptive layer's overscan.
            // Cover the full background and let the launcher supply the outer mask.
            if (opaqueBackground) layer.eraseColor(artwork.getPixel(side / 2, side / 2));
            android.graphics.RectF bounds = new android.graphics.RectF(inset, inset, side - inset, side - inset);
            android.graphics.Paint filter = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
            new android.graphics.Canvas(layer).drawBitmap(artwork, null, bounds, filter);
            writeBitmap(file, layer);
        } finally {
            layer.recycle();
        }
    }

    private static void writeBitmap(File file, Bitmap bitmap) throws IOException {
        try (FileOutputStream output = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("İkon yazılamadı.");
        }
    }

    private void pickExport() {
        if (store.all().isEmpty()) {
            status.setText("Dışa aktarmak için önce ikon seç veya üret.");
            return;
        }
        pickDocument(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "Ikon-Laboratuvari.mtz"), EXPORT_THEME);
    }

    private void openThemes() {
        Intent theme = getPackageManager().getLaunchIntentForPackage("com.android.thememanager");
        if (theme == null) {
            status.setText("Xiaomi Temalar uygulaması bulunamadı.");
            return;
        }
        startActivity(theme);
    }

    private void pickDocument(Intent intent, int requestCode) {
        try {
            startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException error) {
            status.setText("Dosya seçici bulunamadı.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == PICK_IMAGE && IconStore.validPackage(imageTarget)) {
            String pkg = imageTarget;
            imageTarget = null;
            runTask("Resim hazırlanıyor…", () -> {
                store.saveImage(getContentResolver(), uri, pkg);
                return "İkon kaydedildi. Değişiklik için temayı uygula.";
            });
        }
        if (requestCode == EXPORT_THEME) runTask("MTZ hazırlanıyor…", () -> export(uri, archiveIcons(store.all())));
        if (requestCode == EXPORT_PRESET) {
            int style = exportStyle;
            runTask("Tüm uygulamaların ikonları hazırlanıyor…", () -> generatePreset(style, uri));
        }
    }

    private String export(Uri destination, Map<String, File> entries) throws IOException {
        File temp = File.createTempFile("ikonlabor-", ".mtz", getCacheDir());
        try {
            ThemeArchive.exportMtz(temp, entries);
            try (OutputStream output = getContentResolver().openOutputStream(destination, "wt");
                    FileInputStream input = new FileInputStream(temp)) {
                if (output == null) throw new IOException("Dışa aktarma dosyası açılamadı.");
                byte[] data = new byte[16384];
                for (int count; (count = input.read(data)) != -1;) output.write(data, 0, count);
            }
            return "MTZ kaydedildi. Temalar’da içe aktarımı açabilirsin.";
        } finally {
            temp.delete();
        }
    }

    private Map<String, File> archiveIcons(Map<String, File> selected) {
        Map<String, File> files = new LinkedHashMap<>(selected);
        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> activities = getPackageManager().queryIntentActivities(launch, 0);
        Set<String> packageNames = new HashSet<>();
        for (ResolveInfo activity : activities) {
            if (activity.activityInfo != null) packageNames.add(activity.activityInfo.packageName);
        }
        for (ResolveInfo activity : activities) {
            if (activity.activityInfo == null) continue;
            String pkg = activity.activityInfo.packageName;
            String name = activity.activityInfo.name;
            File image = selected.get(pkg);
            if (image == null || name == null) continue;
            if (name.startsWith(".")) name = pkg + name;
            String stem = name.startsWith(pkg + ".") ? name : pkg + "#" + name;
            if (!packageNames.contains(stem) && ThemeArchive.validIconName(stem)) files.putIfAbsent(stem, image);
        }
        return files;
    }

    private void runTask(String message, Job job) {
        pendingJobs++;
        restart.setEnabled(false);
        restart.setAlpha(.5f);
        status.setText(message);
        IO.execute(() -> {
            String result;
            try {
                result = job.run();
            } catch (Exception error) {
                result = error.getMessage();
                if (result == null || result.isEmpty()) result = "İşlem tamamlanamadı.";
            }
            String outcome = result;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                pendingJobs--;
                restart.setEnabled(pendingJobs == 0);
                restart.setAlpha(pendingJobs == 0 ? 1f : .5f);
                status.setText(outcome);
                adapter.notifyDataSetChanged();
            });
        });
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(label);
        view.setTextColor(primary ? Color.rgb(19, 31, 58) : ACCENT);
        view.setTextSize(15);
        view.setBackground(round(primary ? ACCENT : SURFACE, 14));
        return view;
    }

    private GradientDrawable round(int fill, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private interface Job { String run() throws Exception; }

    private static final class App {
        final String pkg;
        final String label;
        final ResolveInfo info;

        App(String pkg, String label, ResolveInfo info) {
            this.pkg = pkg;
            this.label = label;
            this.info = info;
        }
    }

    private final class AppsAdapter extends BaseAdapter {
        @Override public int getCount() { return filtered.size(); }
        @Override public App getItem(int position) { return filtered.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            App app = getItem(position);
            AppRow row = convertView == null ? new AppRow() : (AppRow) convertView;
            Drawable drawable = null;
            if (store.has(app.pkg)) drawable = Drawable.createFromPath(store.icon(app.pkg).getBaseFile().getPath());
            row.icon.setImageDrawable(drawable != null ? drawable : app.info.loadIcon(getPackageManager()));
            row.title.setText(app.label);
            row.detail.setText(drawable == null ? app.pkg : "Özel ikon · " + app.pkg);
            return row;
        }
    }

    private final class AppRow extends LinearLayout {
        final ImageView icon;
        final TextView title;
        final TextView detail;

        AppRow() {
            super(MainActivity.this);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(4), dp(9), dp(4), dp(9));
            setMinimumHeight(dp(66));
            icon = new ImageView(MainActivity.this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
            LinearLayout labels = new LinearLayout(MainActivity.this);
            labels.setOrientation(VERTICAL);
            labels.setPadding(dp(12), 0, 0, 0);
            title = text("", 16, TEXT);
            detail = text("", 12, SECONDARY);
            labels.addView(title);
            labels.addView(detail);
            addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }
}
