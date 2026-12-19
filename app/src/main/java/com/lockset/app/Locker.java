package com.lockset.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

/** وضع Device Owner: إخفاء/تعليق تطبيق الإعدادات = صفر فجوة لأنه مش بيتفتح أصلًا. */
final class Locker {
    static final String SETTINGS = "com.android.settings";
    static final String ACTION_RELOCK = "com.lockset.app.RELOCK";

    private Locker() {}

    private static DevicePolicyManager dpm(Context c) {
        return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    static boolean isOwner(Context c) {
        return dpm(c).isDeviceOwnerApp(c.getPackageName());
    }

    static boolean lock(Context c, boolean lock) {
        if (!isOwner(c)) return false;
        DevicePolicyManager d = dpm(c);
        ComponentName a = new ComponentName(c, AdminReceiver.class);
        if (lock) {
            try { d.setApplicationHidden(a, SETTINGS, true); } catch (Exception ignored) {}
            try { if (d.isApplicationHidden(a, SETTINGS)) return true; } catch (Exception ignored) {}
            try { d.setPackagesSuspended(a, new String[]{SETTINGS}, true); } catch (Exception ignored) {}
            try { return d.isPackageSuspended(a, SETTINGS); } catch (Exception e) { return false; }
        } else {
            try { d.setApplicationHidden(a, SETTINGS, false); } catch (Exception ignored) {}
            try { d.setPackagesSuspended(a, new String[]{SETTINGS}, false); } catch (Exception ignored) {}
            return true;
        }
    }

    static void scheduleRelock(Context c, long ms) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + ms, relockIntent(c));
    }

    private static PendingIntent relockIntent(Context c) {
        Intent i = new Intent(c, RelockReceiver.class).setAction(ACTION_RELOCK);
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, 1, i, f);
    }
}
