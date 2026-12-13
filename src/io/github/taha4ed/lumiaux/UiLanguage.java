package io.github.taha4ed.lumiaux;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

final class UiLanguage {
    private static volatile boolean turkish;

    static Context localized(Context base) {
        String tag = base.getSharedPreferences("ui", 0).getString("language", "en");
        turkish = "tr".equals(tag);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(tag));
        return base.createConfigurationContext(config);
    }

    static String pick(String english, String tr) {
        return turkish ? tr : english;
    }

    static void choose(Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle(pick("Language", "Dil"))
                .setSingleChoiceItems(new String[]{"English", "Türkçe"}, turkish ? 1 : 0, (dialog, index) -> {
                    dialog.dismiss();
                    if (turkish == (index == 1)) return;
                    activity.getSharedPreferences("ui", 0).edit()
                            .putString("language", index == 1 ? "tr" : "en").apply();
                    activity.recreate();
                }).show();
    }
}
