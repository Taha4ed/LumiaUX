package io.github.taha4ed.lumiaux;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.UserManager;
import android.util.AtomicFile;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipFile;

final class NativeTheme {
    private static final String LAUNCHER = "com.miui.home";
    private static final String MISSING = "missing";
    private static final long MAX_ARCHIVE_BYTES = 96L * 1024 * 1024;
    private static final String ROOT_PATHS = "dir=/data/system/theme\ntarget=$dir/icons\n";
    private static final String READ_ARCHIVE =
            "[ ! -L \"$1\" ] || exit 45\n"
            + "if [ ! -e \"$1\" ]; then exit 44; fi\n"
            + "[ -f \"$1\" ] || exit 45\n"
            + "size=$(stat -c %s \"$1\") || exit 45\n"
            + "[ \"$size\" -le 100663296 ] || exit 46\n"
            + "cat \"$1\"\n";
    private final Context context;
    private final File directory;
    private final AtomicFile journal;

    NativeTheme(Context context) {
        this.context = context.getApplicationContext();
        directory = new File(context.getFilesDir(), "native-theme");
        journal = new AtomicFile(new File(directory, "session.json"));
    }

    String launcherVersion() {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(LAUNCHER, 0);
            String version = info.versionName == null ? UiLanguage.pick("Unknown version", "Sürüm bilinmiyor") : info.versionName;
            return version + (hasNativeLauncher(info) ? " · Rust/Flutter" : UiLanguage.pick(" · Unverified build", " · Yapı doğrulanamadı"));
        } catch (PackageManager.NameNotFoundException missing) {
            return UiLanguage.pick("Xiaomi System Launcher not found", "Xiaomi Sistem Başlatıcısı bulunamadı");
        }
    }

    private static boolean hasNativeLauncher(PackageInfo info) {
        if (info.applicationInfo == null) return false;
        String[] splits = info.applicationInfo.splitSourceDirs;
        if (containsNativeLauncher(info.applicationInfo.sourceDir)) return true;
        if (splits != null) {
            for (String split : splits) if (containsNativeLauncher(split)) return true;
        }
        return false;
    }

    private static boolean containsNativeLauncher(String apk) {
        if (apk == null) return false;
        try (ZipFile zip = new ZipFile(apk)) {
            return zip.getEntry("lib/arm64-v8a/libapp_launcher.so") != null
                    || (zip.getEntry("lib/arm64-v8a/libapp.so") != null && zip.getEntry("classes.dex") == null);
        } catch (IOException error) {
            return false;
        }
    }

    String apply(Map<String, File> icons, int applicationCount) throws IOException, InterruptedException {
        ensureTarget();
        if (icons.isEmpty()) return restore();
        File current = File.createTempFile("current-", ".zip", directory);
        File candidate = File.createTempFile("candidate-", ".zip", directory);
        try {
            String active = readArchive("/data/system/theme/icons", current);
            State previous = readState();
            State state = previous;
            if (state == null || !state.matches(active)) {
                String seed = active;
                if (MISSING.equals(active)) {
                    seed = readArchive("/product/media/theme/default/icons", current);
                    if (MISSING.equals(seed)) seed = readArchive("/system/media/theme/default/icons", current);
                }
                if (!MISSING.equals(seed) && !base(seed).exists() && !current.renameTo(base(seed))) {
                    throw new IOException(UiLanguage.pick("Could not save theme backup.", "Tema yedeği saklanamadı."));
                }
                state = new State(active, seed, active, active);
            }
            ThemeArchive.rewrite(MISSING.equals(state.seed) ? null : base(state.seed), candidate, icons);
            if (candidate.length() > MAX_ARCHIVE_BYTES) throw new IOException(UiLanguage.pick("New icon archive exceeds 96 MiB.", "Yeni ikon arşivi 96 MiB sınırını aşıyor."));
            String next = digest(candidate);
            // Record both valid outcomes before the privileged rename so an interrupted write is recoverable.
            writeState(new State(state.original, state.seed, active, next));
            if (!active.equals(next)) commit(active, next, candidate);
            if (previous != null && !state.seed.equals(previous.seed) && !MISSING.equals(previous.seed)) {
                base(previous.seed).delete();
            }
            return applicationCount + UiLanguage.pick(" apps updated. You can refresh the home screen.", " uygulama için ikon yazıldı. Ana ekranı yenileyebilirsin.");
        } finally {
            current.delete();
            candidate.delete();
        }
    }

    String restore() throws IOException, InterruptedException {
        ensureTarget();
        State state = readState();
        if (state == null) return UiLanguage.pick("No theme backup to restore.", "Geri yüklenecek bir tema yedeği yok.");
        File snapshot = File.createTempFile("restore-", ".zip", directory);
        try {
            String active = readArchive("/data/system/theme/icons", snapshot);
            if (!state.matches(active)) throw new IOException(UiLanguage.pick("Active theme has changed. Your current theme was left untouched.", "Etkin tema değişmiş. Şu anki tema olduğu gibi bırakıldı."));
            if (!state.original.equals(active)) {
                File backup = MISSING.equals(state.original) ? null : base(state.seed);
                writeState(new State(state.original, state.seed, active, state.original));
                commit(active, state.original, backup);
            }
            journal.delete();
            if (!MISSING.equals(state.seed)) base(state.seed).delete();
            return UiLanguage.pick("Original icon theme restored. You can refresh the home screen.", "Özgün ikon teması geri yüklendi. Ana ekranı yenileyebilirsin.");
        } finally {
            snapshot.delete();
        }
    }

    void restartLauncher() throws IOException, InterruptedException {
        ensureTarget();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo home = context.getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (home == null || home.activityInfo == null || !LAUNCHER.equals(home.activityInfo.packageName)) {
            throw new IOException(UiLanguage.pick("Xiaomi System Launcher is not the default launcher.", "Varsayılan ana ekran Xiaomi Sistem Başlatıcısı değil."));
        }
        root("am force-stop --user 0 com.miui.home && am start --user 0 -a android.intent.action.MAIN "
                + "-c android.intent.category.HOME -p com.miui.home", null, false);
    }

    private void ensureTarget() throws IOException {
        UserManager users = context.getSystemService(UserManager.class);
        if (users == null || !users.isSystemUser()) throw new IOException(UiLanguage.pick("Only the primary user can write themes.", "Tema yazma yalnızca ana kullanıcıda kullanılabilir."));
        try {
            if (!hasNativeLauncher(context.getPackageManager().getPackageInfo(LAUNCHER, 0))) {
                throw new IOException(UiLanguage.pick("Could not verify the Rust/Flutter Xiaomi System Launcher.", "Rust/Flutter Xiaomi Sistem Başlatıcısı doğrulanamadı."));
            }
        } catch (PackageManager.NameNotFoundException error) {
            throw new IOException(UiLanguage.pick("Xiaomi System Launcher not found.", "Xiaomi Sistem Başlatıcısı bulunamadı."));
        }
        if (!directory.isDirectory() && !directory.mkdir() && !directory.isDirectory()) {
            throw new IOException(UiLanguage.pick("Could not open theme backup folder.", "Tema yedeği için klasör açılamadı."));
        }
    }

    private String readArchive(String source, File copy) throws IOException, InterruptedException {
        boolean exists = root("set -e\nset -- " + quote(source) + "\n" + READ_ARCHIVE, copy, true);
        return exists ? digest(copy) : MISSING;
    }

    private void commit(String expected, String next, File source) throws IOException, InterruptedException {
        String check = "matches() {\n[ ! -L \"$target\" ] || return 1\n"
                + "if [ \"$expected\" = missing ]; then [ ! -e \"$target\" ]; return; fi\n"
                + "[ -f \"$target\" ] || return 1\n"
                + "actual=$(sha256sum \"$target\") || return 1\n[ \"${actual%% *}\" = \"$expected\" ]\n}\n";
        String action = "matches || exit 47\n";
        if (source == null) {
            action += "rm -- \"$target\"\n";
        } else {
            // Xiaomi monitors the theme directory, so prepare the file in its parent on the same mount.
            action += "[ \"$(stat -c %d /data/system)\" = \"$(stat -c %d \"$dir\")\" ] || exit 49\n"
                    + "tmp=$(mktemp /data/system/.ikonlabor.XXXXXX)\ntrap 'rm -f -- \"$tmp\"' EXIT\n"
                    + "cat " + quote(source.getAbsolutePath()) + " > \"$tmp\"\n"
                    + "sum=$(sha256sum \"$tmp\")\n[ \"${sum%% *}\" = " + quote(next) + " ]\n"
                    + "if [ \"$expected\" = missing ]; then\n"
                    + "  owner=system_theme:system_theme; mode=755; label=u:object_r:theme_data_file:s0:c512,c768\n"
                    + "else\n"
                    + "  meta=$(stat -c '%u:%g %a' \"$target\"); owner=${meta%% *}; mode=${meta#* }\n"
                    + "  label=$(ls -Zd \"$target\"); label=${label%% *}\n"
                    + "fi\ncase \"$label\" in u:object_r:theme_data_file:*) ;; *) exit 48 ;; esac\n"
                    + "chown \"$owner\" \"$tmp\"; chmod \"$mode\" \"$tmp\"; chcon \"$label\" \"$tmp\"\n"
                    + "matches || exit 47\nmv -f -- \"$tmp\" \"$target\"\n";
        }
        root("set -e\n" + ROOT_PATHS + "[ -d \"$dir\" ] && [ ! -L \"$dir\" ] || exit 45\n"
                + "expected=" + quote(expected) + "\n" + check + action, null, false);
    }

    private static boolean root(String script, File output, boolean allowMissing) throws IOException, InterruptedException {
        Process process;
        try {
            ProcessBuilder builder = new ProcessBuilder("su", "-c", script);
            builder.redirectOutput(output == null ? new File("/dev/null") : output);
            builder.redirectError(new File("/dev/null"));
            process = builder.start();
        } catch (IOException error) {
            throw new IOException(UiLanguage.pick("Root manager not found.", "Root yöneticisi bulunamadı."), error);
        }
        if (!process.waitFor(75, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException(UiLanguage.pick("Root operation timed out.", "Root işlemi zaman aşımına uğradı."));
        }
        int result = process.exitValue();
        if (result == 0) return true;
        if (result == 44 && allowMissing) return false;
        if (result == 45) throw new IOException(UiLanguage.pick("The Xiaomi theme archive location is unavailable on this ROM.", "Xiaomi tema arşivinin konumu bu ROM’da kullanılamıyor."));
        if (result == 46) throw new IOException(UiLanguage.pick("Active icon archive exceeds 96 MiB.", "Etkin ikon arşivi 96 MiB sınırını aşıyor."));
        if (result == 47) throw new IOException(UiLanguage.pick("Theme changed during the operation. Try again.", "Tema işlem sırasında değişti. Tekrar deneyebilirsin."));
        if (result == 48) throw new IOException(UiLanguage.pick("The archive has a different SELinux label on this ROM.", "Arşivin SELinux etiketi bu ROM’da farklı."));
        if (result == 49) throw new IOException(UiLanguage.pick("The theme archive is on a separate mount. Use MTZ export instead.", "Tema arşivi ayrı bir bağlama noktasında. MTZ dışa aktarımını kullanabilirsin."));
        throw new IOException(UiLanguage.pick("Root operation failed (", "Root işlemi tamamlanamadı (") + result + UiLanguage.pick("). Check permissions in your root manager.", "). Root yöneticisindeki erişimi kontrol et."));
    }

    private static String digest(File file) throws IOException {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (FileInputStream input = new FileInputStream(file)) {
                byte[] data = new byte[16384];
                for (int count; (count = input.read(data)) != -1;) sha.update(data, 0, count);
            }
            StringBuilder hex = new StringBuilder(64);
            for (byte value : sha.digest()) hex.append(Character.forDigit((value >>> 4) & 15, 16))
                    .append(Character.forDigit(value & 15, 16));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static String quote(String value) { return "'" + value.replace("'", "'\"'\"'") + "'"; }

    private File base(String hash) { return new File(directory, "base-" + hash + ".zip"); }

    private State readState() throws IOException {
        if (!journal.getBaseFile().exists()) return null;
        try {
            JSONObject json = new JSONObject(new String(journal.readFully(), StandardCharsets.UTF_8));
            return new State(hash(json.getString("original")), hash(json.getString("seed")),
                    hash(json.getString("before")), hash(json.getString("after")));
        } catch (JSONException error) {
            throw new IOException(UiLanguage.pick("Could not read theme backup details.", "Tema yedeği bilgisi okunamadı."), error);
        }
    }

    private void writeState(State state) throws IOException {
        FileOutputStream output = journal.startWrite();
        try {
            JSONObject json = new JSONObject();
            json.put("original", state.original);
            json.put("seed", state.seed);
            json.put("before", state.before);
            json.put("after", state.after);
            output.write(json.toString().getBytes(StandardCharsets.UTF_8));
            journal.finishWrite(output);
        } catch (IOException | JSONException error) {
            journal.failWrite(output);
            throw new IOException(UiLanguage.pick("Could not save theme operation.", "Tema işlemi kaydedilemedi."), error);
        }
    }

    private static String hash(String value) throws IOException {
        if (MISSING.equals(value) || value.matches("[0-9a-f]{64}")) return value;
        throw new IOException(UiLanguage.pick("Invalid theme backup details.", "Tema yedeği bilgisi geçersiz."));
    }

    private static final class State {
        final String original;
        final String seed;
        final String before;
        final String after;

        State(String original, String seed, String before, String after) {
            this.original = original;
            this.seed = seed;
            this.before = before;
            this.after = after;
        }

        boolean matches(String active) {
            return original.equals(active) || before.equals(active) || after.equals(active);
        }
    }
}
