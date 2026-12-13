package io.github.taha4ed.lumiaux;

import android.app.Application;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Arrays;
import java.util.Objects;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class PaletteHook extends XposedModule {
    private static final String TAG = "LumiaUXPalette";
    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String MODULE_PACKAGE = "io.github.taha4ed.lumiaux";
    private static final String ACTION_PALETTE_CHANGED = MODULE_PACKAGE + ".action.PALETTE_CHANGED";
    private static final long DEBOUNCE_MS = 900;

    private boolean systemUiProcess;
    private boolean installed;

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        systemUiProcess = !param.isSystemServer() && SYSTEM_UI.equals(param.getProcessName());
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!systemUiProcess || !param.isFirstPackage() || !SYSTEM_UI.equals(param.getPackageName())
                || installed) {
            return;
        }
        try {
            hook(Application.class.getDeclaredMethod("attach", Context.class)).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    Application application = (Application) chain.getThisObject();
                    if (SYSTEM_UI.equals(application.getPackageName())) {
                        Handler handler = new Handler(Looper.getMainLooper());
                        // Wait until Android has completed binding System UI's application.
                        handler.post(() -> {
                            try {
                                new PaletteMonitor(application, handler).register();
                            } catch (RuntimeException | LinkageError error) {
                                Log.w(TAG, "Palette observation could not start", error);
                            }
                        });
                    }
                } catch (RuntimeException | LinkageError error) {
                    Log.w(TAG, "Could not schedule palette observation", error);
                }
                return result;
            });
            installed = true;
            log(Log.INFO, TAG, "System UI palette observer registered at Application.attach");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Log.w(TAG, "System UI palette observer unavailable", error);
        }
    }

    private static final class PaletteMonitor implements ComponentCallbacks,
            WallpaperManager.OnColorsChangedListener {
        private static final int[] PALETTE_RESOURCES = {
                android.R.color.system_accent1_100,
                android.R.color.system_accent1_300,
                android.R.color.system_accent1_700,
                android.R.color.system_neutral1_800,
                android.R.color.system_neutral2_700
        };

        private final Application application;
        private final Handler handler;
        private final Runnable notifyModule = this::sendChange;
        private int[] appearance;
        private WallpaperColors wallpaperColors;

        PaletteMonitor(Application application, Handler handler) {
            this.application = application;
            this.handler = handler;
        }

        void register() {
            appearance = snapshot(application.getResources().getConfiguration());
            try {
                application.registerComponentCallbacks(this);
                // Some System UI builds forward configuration internally without calling super.
                BroadcastReceiver fallback = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        if (Intent.ACTION_CONFIGURATION_CHANGED.equals(intent.getAction())) {
                            onConfigurationChanged(application.getResources().getConfiguration());
                        }
                    }
                };
                IntentFilter filter = new IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED);
                if (Build.VERSION.SDK_INT >= 33) {
                    application.registerReceiver(fallback, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    application.registerReceiver(fallback, filter);
                }
            } catch (RuntimeException | LinkageError error) {
                Log.w(TAG, "Configuration observation unavailable", error);
            }
            try {
                WallpaperManager wallpaper = application.getSystemService(WallpaperManager.class);
                if (wallpaper != null) {
                    wallpaperColors = wallpaper.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                    wallpaper.addOnColorsChangedListener(this, handler);
                }
            } catch (RuntimeException | LinkageError error) {
                Log.w(TAG, "Wallpaper color observation unavailable", error);
            }
        }

        @Override
        public void onColorsChanged(WallpaperColors colors, int which) {
            if ((which & WallpaperManager.FLAG_SYSTEM) != 0 && colors != null
                    && !Objects.equals(wallpaperColors, colors)) {
                wallpaperColors = colors;
                scheduleChange();
            }
        }

        @Override
        public void onConfigurationChanged(Configuration configuration) {
            int[] updated = snapshot(configuration);
            if (!Arrays.equals(appearance, updated)) {
                appearance = updated;
                scheduleChange();
            }
        }

        @Override
        public void onLowMemory() {
        }

        private int[] snapshot(Configuration configuration) {
            int[] snapshot = new int[PALETTE_RESOURCES.length + 1];
            snapshot[0] = configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK;
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    for (int i = 0; i < PALETTE_RESOURCES.length; i++) {
                        snapshot[i + 1] = application.getColor(PALETTE_RESOURCES[i]);
                    }
                } catch (RuntimeException | LinkageError error) {
                    Arrays.fill(snapshot, 1, snapshot.length, 0);
                }
            }
            return snapshot;
        }

        private void scheduleChange() {
            handler.removeCallbacks(notifyModule);
            handler.postDelayed(notifyModule, DEBOUNCE_MS);
        }

        private void sendChange() {
            try {
                Intent intent = new Intent(ACTION_PALETTE_CHANGED);
                intent.setComponent(new ComponentName(MODULE_PACKAGE, MODULE_PACKAGE + ".PaletteReceiver"));
                application.sendBroadcast(intent);
            } catch (RuntimeException | LinkageError error) {
                Log.w(TAG, "Palette change could not be delivered", error);
            }
        }
    }
}
