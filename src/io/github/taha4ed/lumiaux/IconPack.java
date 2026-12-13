package io.github.taha4ed.lumiaux;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class IconPack {
    private static final String[] ACTIONS = {"com.novalauncher.THEME", "org.adw.ActivityStarter.THEMES",
            "com.anddoes.launcher.THEME", "com.teslacoilsw.launcher.THEME"};
    private final Resources resources;
    private final String name;
    private final Map<String, String> components = new LinkedHashMap<>();
    private final Map<String, String> packages = new LinkedHashMap<>();

    static Map<String, String> available(PackageManager pm) {
        Map<String, String> packs = new LinkedHashMap<>();
        for (String action : ACTIONS) {
            List<ResolveInfo> activities = pm.queryIntentActivities(new Intent(action), 0);
            for (ResolveInfo entry : activities) {
                if (entry.activityInfo == null) continue;
                packs.put(entry.activityInfo.packageName, entry.loadLabel(pm).toString());
            }
        }
        return packs;
    }

    IconPack(PackageManager pm, String name) throws PackageManager.NameNotFoundException, IOException {
        this.name = name;
        resources = pm.getResourcesForApplication(name);
        int id = resources.getIdentifier("appfilter", "xml", name);
        try {
            if (id != 0) {
                try (android.content.res.XmlResourceParser xml = resources.getXml(id)) { read(xml); }
            } else {
                try (InputStream stream = resources.getAssets().open("appfilter.xml")) {
                    XmlPullParser xml = Xml.newPullParser();
                    xml.setInput(stream, null);
                    read(xml);
                }
            }
        } catch (XmlPullParserException error) {
            throw new IOException("İkon paketinin appfilter.xml dosyası okunamadı.", error);
        }
    }

    Drawable icon(String packageName, String activity) {
        String entry = components.get(packageName + "/" + activity);
        if (entry == null) entry = packages.get(packageName);
        if (entry == null) return null;
        int id = resources.getIdentifier(entry, "drawable", name);
        if (id == 0) id = resources.getIdentifier(entry, "mipmap", name);
        try {
            return id == 0 ? null : resources.getDrawable(id, null);
        } catch (Resources.NotFoundException error) {
            return null;
        }
    }

    private void read(XmlPullParser xml) throws IOException, XmlPullParserException {
        for (int token = xml.next(); token != XmlPullParser.END_DOCUMENT; token = xml.next()) {
            if (token != XmlPullParser.START_TAG || !"item".equals(xml.getName())) continue;
            String key = xml.getAttributeValue(null, "component");
            String drawable = xml.getAttributeValue(null, "drawable");
            if (key == null || !key.startsWith("ComponentInfo{") || !key.endsWith("}") || drawable == null) continue;
            if (!drawable.matches("[a-z][a-z0-9_]{0,127}")) continue;
            String component = key.substring(14, key.length() - 1);
            int slash = component.indexOf('/');
            if (slash <= 0 || slash >= component.length() - 1) continue;
            String pkg = component.substring(0, slash);
            if (!IconStore.validPackage(pkg)) continue;
            String activity = component.substring(slash + 1);
            if (activity.startsWith(".")) activity = pkg + activity;
            components.putIfAbsent(pkg + "/" + activity, drawable);
            packages.putIfAbsent(pkg, drawable);
            if (components.size() >= 100000) break;
        }
    }
}
