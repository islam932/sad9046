package com.lockset.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class RelockReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Prefs.modeB(c)) Locker.lock(c, true);
    }
}
