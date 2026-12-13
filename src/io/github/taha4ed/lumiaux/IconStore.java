package io.github.taha4ed.lumiaux;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

final class IconStore {
    private static final int SIZE = 256;
    private static final Pattern PACKAGE = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_]*(?:\\.[a-zA-Z_][a-zA-Z0-9_]*)+");
    private final File directory;

    IconStore(Context context) {
        directory = new File(context.getFilesDir(), "icons");
    }

    static boolean validPackage(String name) {
        return name != null && name.length() <= 255 && PACKAGE.matcher(name).matches();
    }

    AtomicFile icon(String pkg) {
        if (!validPackage(pkg)) throw new IllegalArgumentException(UiLanguage.pick("Invalid package name.", "Geçersiz paket adı."));
        return new AtomicFile(new File(directory, pkg + ".png"));
    }

    boolean has(String pkg) {
        return validPackage(pkg) && icon(pkg).getBaseFile().isFile();
    }

    void remove(String pkg) throws IOException {
        AtomicFile file = icon(pkg);
        file.delete();
        if (file.getBaseFile().exists()) throw new IOException(UiLanguage.pick("Could not delete icon.", "İkon silinemedi."));
    }

    Map<String, File> all() {
        Map<String, File> icons = new LinkedHashMap<>();
        String[] names = directory.list();
        if (names == null) return icons;
        Arrays.sort(names);
        for (String name : names) {
            if (!name.endsWith(".png")) continue;
            String pkg = name.substring(0, name.length() - 4);
            if (has(pkg)) icons.put(pkg, icon(pkg).getBaseFile());
        }
        return icons;
    }

    void saveImage(ContentResolver resolver, Uri uri, String pkg) throws IOException {
        if (android.os.Build.VERSION.SDK_INT < 28) {
            saveImageLegacy(resolver, uri, pkg);
            return;
        }
        Bitmap decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
            int width = info.getSize().getWidth();
            int height = info.getSize().getHeight();
            int longest = Math.max(width, height);
            if (longest > SIZE * 2) {
                float scale = (float) (SIZE * 2) / longest;
                decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
            }
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        saveFit(pkg, decoded);
    }

    private void saveImageLegacy(ContentResolver resolver, Uri uri, String pkg) throws IOException {
        android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (java.io.InputStream input = resolver.openInputStream(uri)) {
            android.graphics.BitmapFactory.decodeStream(input, null, options);
        }
        int longest = Math.max(options.outWidth, options.outHeight);
        if (longest <= 0) throw new IOException(UiLanguage.pick("Could not read image.", "Resim okunamadı."));
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (longest / options.inSampleSize > SIZE * 2) options.inSampleSize *= 2;
        try (java.io.InputStream input = resolver.openInputStream(uri)) {
            Bitmap bitmap = android.graphics.BitmapFactory.decodeStream(input, null, options);
            if (bitmap == null) throw new IOException(UiLanguage.pick("Could not read image.", "Resim okunamadı."));
            saveFit(pkg, bitmap);
        }
    }

    private void saveFit(String pkg, Bitmap decoded) throws IOException {
        Bitmap icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        try {
            float scale = (float) SIZE / Math.max(decoded.getWidth(), decoded.getHeight());
            float width = decoded.getWidth() * scale;
            float height = decoded.getHeight() * scale;
            RectF box = new RectF((SIZE - width) / 2, (SIZE - height) / 2,
                    (SIZE + width) / 2, (SIZE + height) / 2);
            new Canvas(icon).drawBitmap(decoded, null, box, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
            savePng(pkg, icon);
        } finally {
            decoded.recycle();
            icon.recycle();
        }
    }

    void saveDrawable(String pkg, Drawable source, boolean grayscale) throws IOException {
        Bitmap icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Rect original = new Rect(source.getBounds());
        try {
            int width = source.getIntrinsicWidth();
            int height = source.getIntrinsicHeight();
            float scale = (float) SIZE / Math.max(Math.max(width, height), 1);
            int insetX = width > 0 && height > 0 ? (SIZE - Math.round(width * scale)) / 2 : 0;
            int insetY = width > 0 && height > 0 ? (SIZE - Math.round(height * scale)) / 2 : 0;
            source.setBounds(insetX, insetY, SIZE - insetX, SIZE - insetY);
            Canvas canvas = new Canvas(icon);
            if (grayscale) {
                ColorMatrix matrix = new ColorMatrix();
                matrix.setSaturation(0);
                Paint filter = new Paint();
                filter.setColorFilter(new ColorMatrixColorFilter(matrix));
                int layer = canvas.saveLayer(0, 0, SIZE, SIZE, filter);
                source.draw(canvas);
                canvas.restoreToCount(layer);
            } else {
                source.draw(canvas);
            }
            savePng(pkg, icon);
        } finally {
            source.setBounds(original);
            icon.recycle();
        }
    }

    private void savePng(String pkg, Bitmap bitmap) throws IOException {
        if (!directory.isDirectory() && !directory.mkdir() && !directory.isDirectory()) {
            throw new IOException(UiLanguage.pick("Could not create icon folder.", "İkon klasörü oluşturulamadı."));
        }
        AtomicFile file = icon(pkg);
        FileOutputStream output = file.startWrite();
        try {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException(UiLanguage.pick("Could not write PNG.", "PNG yazılamadı."));
            file.finishWrite(output);
        } catch (IOException | RuntimeException error) {
            file.failWrite(output);
            throw error;
        }
    }
}
