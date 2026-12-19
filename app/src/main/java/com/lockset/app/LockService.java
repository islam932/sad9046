package com.lockset.app;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class LockService extends AccessibilityService {
    // أضف هنا أي باكدج تاني عايز تقفله
    private static final Set<String> TARGETS =
            new HashSet<>(Arrays.asList("com.android.settings"));
    private static final Set<String> IGNORE =
            new HashSet<>(Arrays.asList("com.android.systemui", "android"));

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Set<String> labels = new HashSet<>();
    private WindowManager wm;
    private FrameLayout overlay;
    private boolean unlocked = false;
    private boolean settingsFg = false;
    private boolean receiverOn = false;

    private final Runnable preemptTimeout = () -> {
        if (!settingsFg) hideOverlay();
    };

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            unlocked = false;
            if (settingsFg) showOverlay();
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        labels.add("settings");
        labels.add("الإعدادات");
        labels.add("إعدادات");
        try {
            PackageManager pm = getPackageManager();
            String l = pm.getApplicationLabel(pm.getApplicationInfo("com.android.settings", 0))
                    .toString().trim().toLowerCase(Locale.ROOT);
            labels.add(l);
        } catch (Exception ignored) {
        }
        if (!receiverOn) {
            registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
            receiverOn = true;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        CharSequence p = e.getPackageName();
        if (p == null) return;
        String pkg = p.toString();
        if (pkg.equals(getPackageName())) return;

        int type = e.getEventType();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (TARGETS.contains(pkg)) {
                settingsFg = true;
                h.removeCallbacks(preemptTimeout);
                if (!unlocked) showOverlay();
            } else if (IGNORE.contains(pkg) || isIme(pkg)) {
                // نافذة نظام أو كيبورد: نتجاهلها
            } else {
                settingsFg = false;
                unlocked = false;
                h.removeCallbacks(preemptTimeout);
                hideOverlay();
            }
        } else if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // التغطية الاستباقية: الضغط على أيقونة الإعدادات قبل ما التطبيق يظهر
            if (!unlocked && !TARGETS.contains(pkg)
                    && (pkg.equals(launcherPkg()) || pkg.equals("com.android.systemui"))
                    && looksLikeSettings(e)) {
                settingsFg = false;
                showOverlay();
                h.removeCallbacks(preemptTimeout);
                h.postDelayed(preemptTimeout, 1500);
            }
        }
    }

    private boolean looksLikeSettings(AccessibilityEvent e) {
        for (CharSequence t : e.getText()) if (match(t)) return true;
        return match(e.getContentDescription());
    }

    private boolean match(CharSequence s) {
        return s != null && labels.contains(s.toString().trim().toLowerCase(Locale.ROOT));
    }

    private String launcherPkg() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) return ri.activityInfo.packageName;
        } catch (Exception ignored) {
        }
        return "";
    }

    private boolean isIme(String pkg) {
        try {
            String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (s == null) return false;
            ComponentName cn = ComponentName.unflattenFromString(s);
            return cn != null && cn.getPackageName().equals(pkg);
        } catch (Exception e) {
            return false;
        }
    }

    private void showOverlay() {
        if (overlay != null) return;
        if (!Prefs.hasPin(this)) return; // لسه مفيش رقم سري
        FrameLayout root = new FrameLayout(this) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent ev) {
                if (ev.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) cancel();
                    return true;
                }
                return super.dispatchKeyEvent(ev);
            }
        };
        root.setBackgroundColor(0xFF0E1116);
        final PinPad[] pad = new PinPad[1];
        pad[0] = new PinPad(this, "الإعدادات مقفولة — اكتب الرقم السري",
                Prefs.pinLen(this), "رجوع", new PinPad.Listener() {
            @Override
            public void onPin(String pin) {
                if (Prefs.check(LockService.this, pin)) {
                    unlocked = true;
                    hideOverlay();
                } else {
                    pad[0].error("الرقم غلط");
                }
            }

            @Override
            public void onCancel() {
                cancel();
            }
        });
        root.addView(pad[0], new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);

        WindowManager.LayoutParams wp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE);
        try {
            wm.addView(root, wp);
            overlay = root;
            root.requestFocus();
        } catch (Exception ignored) {
        }
    }

    private void cancel() {
        performGlobalAction(GLOBAL_ACTION_HOME);
        h.postDelayed(this::hideOverlay, 800);
    }

    private void hideOverlay() {
        if (overlay != null) {
            try {
                wm.removeView(overlay);
            } catch (Exception ignored) {
            }
            overlay = null;
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanup();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanup();
        super.onDestroy();
    }

    private void cleanup() {
        hideOverlay();
        if (receiverOn) {
            try {
                unregisterReceiver(screenOff);
            } catch (Exception ignored) {
            }
            receiverOn = false;
        }
    }
}
