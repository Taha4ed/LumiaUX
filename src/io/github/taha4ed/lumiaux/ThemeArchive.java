package io.github.taha4ed.lumiaux;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

final class ThemeArchive {
    private static final String DRAWABLE_DIRECTORY = "res/drawable-xxhdpi/";
    private static final String FANCY_DIRECTORY = "fancy_icons/";
    private static final String NIGHT_DIRECTORY = "nightmode/";
    private static final int ICON_SIZE = 256;
    private static final int MAX_PNG_BYTES = 1024 * 1024;
    private static final int MAX_ENTRY_BYTES = 32 * 1024 * 1024;
    private static final long MAX_ARCHIVE_BYTES = 512L * 1024 * 1024;
    private static final int MAX_ENTRIES = 60_000;
    private static final String CLASS_NAME = "[A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)*";
    private static final Pattern ICON_NAME = Pattern.compile(CLASS_NAME + "(?:#" + CLASS_NAME + ")?");
    private static final byte[] PNG_HEADER = {
            (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R'
    };
    private static final String DESCRIPTION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<MIUI-Theme>\n"
            + "  <title>LumiaUX</title>\n"
            + "  <designer>LumiaUX</designer>\n"
            + "  <author>LumiaUX (based on CherryPick Icons)</author>\n"
            + "  <version>1.0</version>\n"
            + "  <uiVersion>13</uiVersion>\n"
            + "  <description>Custom app icons</description>\n"
            + "</MIUI-Theme>\n";

    private ThemeArchive() {}

    static boolean validIconName(String name) {
        return name != null && name.length() <= 255 && ICON_NAME.matcher(name).matches();
    }

    /** Rebuild from the original theme snapshot. A null base creates an icons-only ZIP. */
    static void rewrite(File baseZip, File resultZip, Map<String, File> overrides) throws IOException {
        rewrite(baseZip, resultZip, overrides, Collections.emptyMap());
    }

    static void rewrite(File baseZip, File resultZip, Map<String, File> day, Map<String, File> night)
            throws IOException {
        if (baseZip != null && baseZip.getCanonicalFile().equals(resultZip.getCanonicalFile())) {
            throw new IOException(UiLanguage.pick("Source and output archives must be separate files.", "Kaynak ve çıktı arşivleri ayrı dosyalar olmalı."));
        }
        Map<String, File> dayIcons = validateOverrides(day);
        Map<String, File> nightIcons = validateOverrides(night);
        writeArchive(resultZip, output -> writeIcons(baseZip, output, dayIcons, nightIcons));
    }

    static void exportMtz(File destination, Map<String, File> overrides) throws IOException {
        exportMtz(destination, overrides, Collections.emptyMap());
    }

    static void exportMtz(File destination, Map<String, File> day, Map<String, File> night) throws IOException {
        Map<String, File> dayIcons = validateOverrides(day);
        Map<String, File> nightIcons = validateOverrides(night);
        if (dayIcons.isEmpty() && nightIcons.isEmpty()) {
            throw new IOException(UiLanguage.pick("No icons to export.", "Dışa aktarılacak simge yok."));
        }
        File inner = File.createTempFile("icon-theme-", ".zip", destination.getAbsoluteFile().getParentFile());
        try {
            CRC32 iconsCrc = new CRC32();
            try (ZipOutputStream output = new ZipOutputStream(new CheckedOutputStream(
                    new BufferedOutputStream(new FileOutputStream(inner)), iconsCrc))) {
                writeIcons(null, output, dayIcons, nightIcons);
            }
            writeArchive(destination, output -> {
                output.putNextEntry(new ZipEntry("description.xml"));
                output.write(DESCRIPTION.getBytes(StandardCharsets.UTF_8));
                output.closeEntry();
                output.putNextEntry(storedEntry("icons", inner.length(), iconsCrc.getValue()));
                try (InputStream input = new BufferedInputStream(new FileInputStream(inner))) {
                    transfer(input, output, new byte[32 * 1024], MAX_ARCHIVE_BYTES, null);
                }
                output.closeEntry();
                writePreview(output, dayIcons.isEmpty() ? nightIcons : dayIcons);
            });
        } finally {
            inner.delete();
        }
    }

    private static Map<String, File> validateOverrides(Map<String, File> overrides) throws IOException {
        if (overrides.size() > MAX_ENTRIES) {
            throw new IOException(UiLanguage.pick("Too many icons in archive.", "Arşivde çok fazla simge var."));
        }
        Map<String, File> icons = new TreeMap<>();
        for (Map.Entry<String, File> override : overrides.entrySet()) {
            String packageName = override.getKey();
            if (!validIconName(packageName) || override.getValue() == null) {
                throw new IOException(UiLanguage.pick("Invalid icon entry.", "Geçersiz simge kaydı."));
            }
            icons.put(packageName, override.getValue());
        }
        return icons;
    }

    private static void writeIcons(File base, ZipOutputStream output, Map<String, File> dayIcons,
                                   Map<String, File> nightIcons) throws IOException {
        long remaining = MAX_ARCHIVE_BYTES;
        Map<String, File> nightReplacements = new TreeMap<>(nightIcons);
        int count = dayIcons.size() + nightReplacements.size();
        if (base != null) {
            if (!base.isFile() || base.length() > MAX_ARCHIVE_BYTES) {
                throw new IOException(UiLanguage.pick("Base icon archive is unreadable or too large.", "Temel simge arşivi okunamıyor veya çok büyük."));
            }
            byte[] buffer = new byte[32 * 1024];
            try (ZipFile zip = new ZipFile(base)) {
                if (zip.size() > MAX_ENTRIES) {
                    throw new IOException(UiLanguage.pick("Too many files in base icon archive.", "Temel simge arşivinde çok fazla dosya var."));
                }
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    validateEntryName(name);
                    boolean night = name.startsWith(NIGHT_DIRECTORY);
                    String relativePath = night ? name.substring(NIGHT_DIRECTORY.length()) : name;
                    String owner = iconOwner(relativePath);
                    if (night && dayIcons.containsKey(owner)
                            && nightReplacements.putIfAbsent(owner, dayIcons.get(owner)) == null) {
                        count++;
                    }
                    if ((night ? nightReplacements : dayIcons).containsKey(owner)) {
                        continue;
                    }
                    long limit = Math.min(remaining, MAX_ENTRY_BYTES);
                    if (++count > MAX_ENTRIES || entry.getSize() < 0 || entry.getSize() > limit) {
                        throw new IOException(UiLanguage.pick("Base icon archive exceeds limits.", "Temel simge arşivi sınırları aşıyor."));
                    }
                    remaining -= copyEntry(zip, entry, output, buffer, limit);
                }
            }
        }
        if (count > MAX_ENTRIES) {
            throw new IOException(UiLanguage.pick("Too many icons in archive.", "Arşivde çok fazla simge var."));
        }
        // Only generated glass presets have paired layers next to their flat fallback.
        for (Map.Entry<String, File> entry : dayIcons.entrySet()) {
            File image = entry.getValue();
            File layers = new File(image.getParentFile(), "layers");
            File foreground = new File(layers, image.getName());
            if (!foreground.isFile()) continue;
            byte[] plate = readIcon(new File(layers, "plate.png"));
            byte[] logo = readIcon(foreground);
            remaining -= plate.length + logo.length;
            count += 2;
            if (count > MAX_ENTRIES || remaining < 0) throw new IOException(UiLanguage.pick("Layer limit exceeded.", "Katman sınırı aşıldı."));
            String stem = DRAWABLE_DIRECTORY + entry.getKey() + "/";
            writeStored(output, stem + "0.png", plate);
            writeStored(output, stem + "1.png", logo);
        }
        remaining = writeOverrides(output, DRAWABLE_DIRECTORY, dayIcons, remaining);
        remaining = writeOverrides(output, NIGHT_DIRECTORY + DRAWABLE_DIRECTORY, nightReplacements, remaining);
    }

    private static long writeOverrides(ZipOutputStream output, String directory, Map<String, File> icons,
                                       long remaining) throws IOException {
        for (Map.Entry<String, File> icon : icons.entrySet()) {
            byte[] png = readIcon(icon.getValue());
            remaining -= png.length;
            if (remaining < 0) {
                throw new IOException(UiLanguage.pick("Icon archive is too large.", "Simge arşivi çok büyük."));
            }
            writeStored(output, directory + icon.getKey() + ".png", png);
        }
        return remaining;
    }

    private static String iconOwner(String name) {
        if (name.startsWith(DRAWABLE_DIRECTORY)) {
            String relativePath = name.substring(DRAWABLE_DIRECTORY.length());
            int separator = relativePath.indexOf('/');
            if (separator < 0 && relativePath.endsWith(".png")) {
                return relativePath.substring(0, relativePath.length() - 4);
            }
            if (separator >= 0) {
                String layer = relativePath.substring(separator + 1);
                if (layer.isEmpty() || layer.equals("0.png") || layer.equals("1.png")) {
                    return relativePath.substring(0, separator);
                }
            }
        }
        // Static replacements own the corresponding return-to-home animation too.
        for (String prefix : new String[]{"layer_animating_icons/", "animating_icons/"}) {
            if (name.startsWith(prefix)) {
                int end = name.indexOf('/', prefix.length());
                if (end > prefix.length()) return name.substring(prefix.length(), end);
            }
        }
        if (name.startsWith(FANCY_DIRECTORY)) {
            int end = name.indexOf('/', FANCY_DIRECTORY.length());
            if (end >= 0) {
                return name.substring(FANCY_DIRECTORY.length(), end);
            }
        }
        return "";
    }

    private static void validateEntryName(String name) throws IOException {
        if (name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0
                || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0) {
            throw new IOException(UiLanguage.pick("Invalid theme archive path.", "Geçersiz tema arşivi yolu."));
        }
        for (String segment : name.split("/")) {
            if (segment.equals("..") || segment.equals(".")) {
                throw new IOException(UiLanguage.pick("Invalid theme archive path.", "Geçersiz tema arşivi yolu."));
            }
        }
    }

    private static long copyEntry(ZipFile zip, ZipEntry source, ZipOutputStream output,
                                  byte[] buffer, long limit) throws IOException {
        ZipEntry entry = new ZipEntry(source.getName());
        entry.setMethod(source.getMethod());
        if (source.getTime() >= 0) {
            entry.setTime(source.getTime());
        }
        if (source.getComment() != null) {
            entry.setComment(source.getComment());
        }
        if (source.getMethod() == ZipEntry.STORED) {
            entry.setSize(source.getSize());
            entry.setCrc(source.getCrc());
        }
        output.putNextEntry(entry);
        CRC32 crc = new CRC32();
        long size;
        try (InputStream input = zip.getInputStream(source)) {
            size = transfer(input, output, buffer, limit, crc);
        }
        if (size != source.getSize() || crc.getValue() != source.getCrc()) {
            throw new IOException(UiLanguage.pick("Base icon archive is corrupt.", "Temel simge arşivi bozuk."));
        }
        output.closeEntry();
        return size;
    }

    private static long transfer(InputStream input, OutputStream output, byte[] buffer,
                                 long limit, CRC32 crc) throws IOException {
        long size = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            size += read;
            if (size > limit) {
                throw new IOException(UiLanguage.pick("Theme archive exceeds size limit.", "Tema arşivi boyut sınırını aşıyor."));
            }
            if (crc != null) {
                crc.update(buffer, 0, read);
            }
            output.write(buffer, 0, read);
        }
        return size;
    }

    private static byte[] readIcon(File file) throws IOException {
        long size = file.length();
        if (!file.isFile() || size < 45 || size > MAX_PNG_BYTES) {
            throw new IOException(UiLanguage.pick("Icon file is unreadable or too large.", "Simge dosyası okunamıyor veya çok büyük."));
        }
        byte[] png = new byte[(int) size];
        try (DataInputStream input = new DataInputStream(new FileInputStream(file))) {
            input.readFully(png);
            if (input.read() != -1) {
                throw new IOException(UiLanguage.pick("Icon file changed while writing archive.", "Arşiv yazılırken simge dosyası değişti."));
            }
        }
        ByteBuffer header = ByteBuffer.wrap(png);
        if (!Arrays.equals(PNG_HEADER, Arrays.copyOf(png, PNG_HEADER.length))
                || header.getInt(16) != ICON_SIZE || header.getInt(20) != ICON_SIZE) {
            throw new IOException(UiLanguage.pick("Icon must be a 256 × 256 PNG.", "Simge 256 × 256 PNG olmalı."));
        }
        return png;
    }

    private static void writeStored(ZipOutputStream output, String name, byte[] bytes) throws IOException {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        output.putNextEntry(storedEntry(name, bytes.length, crc.getValue()));
        output.write(bytes);
        output.closeEntry();
    }

    private static ZipEntry storedEntry(String name, long size, long crc) {
        ZipEntry entry = new ZipEntry(name);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(size);
        entry.setCrc(crc);
        return entry;
    }

    private static void writePreview(ZipOutputStream output, Map<String, File> icons) throws IOException {
        Bitmap preview = Bitmap.createBitmap(420, 640, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(preview);
            canvas.drawColor(0xff202733);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            int index = 0;
            for (File icon : icons.values()) {
                Bitmap bitmap = BitmapFactory.decodeFile(icon.getPath());
                if (bitmap == null) {
                    throw new IOException(UiLanguage.pick("Could not read icon preview.", "Simge önizlemesi okunamıyor."));
                }
                try {
                    int x = 64 + 180 * (index % 2);
                    int y = 78 + 180 * (index / 2);
                    canvas.drawBitmap(bitmap, null, new Rect(x, y, x + 112, y + 112), paint);
                } finally {
                    bitmap.recycle();
                }
                if (++index == 6) {
                    break;
                }
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            if (!preview.compress(Bitmap.CompressFormat.PNG, 100, png)) {
                throw new IOException(UiLanguage.pick("Could not write icon preview.", "Simge önizlemesi yazılamadı."));
            }
            writeStored(output, "preview/preview_icons_0.png", png.toByteArray());
        } finally {
            preview.recycle();
        }
    }

    private interface ArchiveWriter {
        void write(ZipOutputStream output) throws IOException;
    }

    private static ZipOutputStream openZip(File file) throws IOException {
        return new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)));
    }

    private static void writeArchive(File destination, ArchiveWriter writer) throws IOException {
        File temp = File.createTempFile("icon-theme-", ".zip", destination.getAbsoluteFile().getParentFile());
        try {
            try (ZipOutputStream output = openZip(temp)) {
                writer.write(output);
            }
            Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            temp.delete();
        }
    }
}
