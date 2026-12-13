package io.github.taha4ed.lumiaux;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class PaletteReceiver extends BroadcastReceiver {
    static final String ACTION = "io.github.taha4ed.lumiaux.action.PALETTE_CHANGED";
    static final String PREFS = "palette_bridge";

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("last_event", System.currentTimeMillis()).apply();
    }
}
