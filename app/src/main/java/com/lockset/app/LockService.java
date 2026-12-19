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
import android.view.accessibility.AccessibilityNodeInfo;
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

    // شاشات داخل اللانشر (إعدادات الشاشة الرئيسية / إخفاء التطبيقات) بتتقفل برضو
    private static final String[] LAUNCHER_HINTS = {};
    private static final java.util.LinkedList<String> RECENT = new java.util.LinkedList<>();

    static synchronized void log(String s) {
        RECENT.addFirst(s);
        while (RECENT.size() > 30) RECENT.removeLast();
    }

    static synchronized String dump() {
        if (RECENT.isEmpty()) return "مفيش بيانات لسه (اتأكد إن الخدمة شغالة)";
        StringBuilder sb = new StringBuilder();
        for (String x : RECENT) sb.append(x).append("\n");
        return sb.toString();
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    static LockService instance;
    private boolean pending = false;
    private boolean cleaning = false;
    private int cleanTries = 0;
    private FrameLayout cover;
    private static final Set<String> CLEAR_LABELS = new HashSet<>(Arrays.asList(
            "close all", "clear all", "dismiss all", "إغلاق الكل", "اغلاق الكل",
            "مسح الكل", "إزالة الكل", "إغلاق جميع التطبيقات"));
    private String cachedLauncher = null;
    private final Set<String> labels = new HashSet<>();
    private WindowManager wm;
    private FrameLayout overlay;
    private boolean unlocked = false;
    private boolean settingsFg = false;
    private boolean receiverOn = false;

    private final Runnable preemptTimeout = () -> {
        pending = false;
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
        instance = this;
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
        if (cleaning) return;

        int type = e.getEventType();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            String cls = e.getClassName() == null ? "" : e.getClassName().toString();
            log(pkg + " / " + cls);
            if (isTargetWindow(pkg, cls)) {
                settingsFg = true;
                pending = false;
                h.removeCallbacks(preemptTimeout);
                if (!unlocked) showOverlay();
            } else if (IGNORE.contains(pkg) || isIme(pkg)) {
                // نافذة نظام أو كيبورد: نتجاهلها
            } else if (pending && pkg.equals(launcherPkg())) {
                // قائمة/أنيميشن اللانشر بعد الضغط: سيب التغطية الاستباقية
            } else {
                boolean wasUsing = settingsFg;
                settingsFg = false;
                unlocked = false;
                h.removeCallbacks(preemptTimeout);
                hideOverlay();
                // خرج من الإعدادات للشاشة الرئيسية: شيلها من التطبيقات الحديثة
                if (wasUsing && Prefs.autoClean(this) && pkg.equals(launcherPkg())
                        && !cls.toLowerCase(Locale.ROOT).contains("recents")) {
                    startCleanup();
                }
            }
        } else if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // التغطية الاستباقية: الضغط على أيقونة الإعدادات قبل ما التطبيق يظهر
            if (!unlocked && !TARGETS.contains(pkg)
                    && (pkg.equals(launcherPkg()) || pkg.equals("com.android.systemui"))
                    && looksLikeSettings(e)) {
                settingsFg = false;
                pending = true;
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

    private boolean isTargetWindow(String pkg, String cls) {
        if (TARGETS.contains(pkg)) return true;
        if (pkg.equals(launcherPkg())) {
            String c = cls.toLowerCase(Locale.ROOT);
            for (String k : LAUNCHER_HINTS) if (c.contains(k)) return true;
        }
        return false;
    }

    private String launcherPkg() {
        if (cachedLauncher == null || cachedLauncher.isEmpty()) cachedLauncher = computeLauncherPkg();
        return cachedLauncher;
    }

    private String computeLauncherPkg() {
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
        if (Prefs.autoClean(this)) {
            startCleanup();
            return;
        }
        performGlobalAction(GLOBAL_ACTION_HOME);
        h.postDelayed(this::hideOverlay, 800);
    }

    void manualCleanup() {
        h.post(this::startCleanup);
    }

    // ---------- تنظيف التطبيقات الحديثة ----------
    private void startCleanup() {
        if (cleaning) return;
        cleaning = true;
        cleanTries = 0;
        showCover();
        hideOverlay();
        settingsFg = false;
        unlocked = false;
        pending = false;
        h.removeCallbacks(preemptTimeout);
        performGlobalAction(GLOBAL_ACTION_RECENTS);
        h.postDelayed(this::tryClear, 700);
        h.postDelayed(() -> {
            if (cleaning) {
                hideCover();
                cleaning = false;
            }
        }, 6000);
    }

    private void tryClear() {
        if (!cleaning) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            CharSequence rp = root.getPackageName();
            String rps = rp == null ? "" : rp.toString();
            if (rps.equals(launcherPkg()) || rps.equals("com.android.systemui")) {
                AccessibilityNodeInfo btn = findClear(root);
                if (btn != null && clickUp(btn)) {
                    h.postDelayed(this::finishCleanup, 500);
                    return;
                }
            }
        }
        if (++cleanTries < 6) {
            h.postDelayed(this::tryClear, 250);
            return;
        }
        StringBuilder sb = new StringBuilder();
        collect(root, sb, new int[]{0});
        log("RECENTS-NODES " + sb);
        finishCleanup();
    }

    private void finishCleanup() {
        performGlobalAction(GLOBAL_ACTION_HOME);
        h.postDelayed(() -> {
            hideCover();
            cleaning = false;
        }, 600);
    }

    private AccessibilityNodeInfo findClear(AccessibilityNodeInfo n) {
        if (n == null) return null;
        String t = n.getText() == null ? "" : n.getText().toString().trim().toLowerCase(Locale.ROOT);
        String d = n.getContentDescription() == null ? ""
                : n.getContentDescription().toString().trim().toLowerCase(Locale.ROOT);
        String id = n.getViewIdResourceName() == null ? ""
                : n.getViewIdResourceName().toLowerCase(Locale.ROOT);
        if (CLEAR_LABELS.contains(t) || CLEAR_LABELS.contains(d)
                || id.contains("clear_all") || id.contains("close_all")
                || id.contains("dismiss_all") || id.contains("clearall")) {
            return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findClear(n.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    private boolean clickUp(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo c = n;
        while (c != null) {
            if (c.isClickable() && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            c = c.getParent();
        }
        return false;
    }

    private void collect(AccessibilityNodeInfo n, StringBuilder sb, int[] cnt) {
        if (n == null || cnt[0] > 60) return;
        cnt[0]++;
        if (n.getText() != null || n.getContentDescription() != null || n.getViewIdResourceName() != null) {
            sb.append("[").append(n.getText()).append("|").append(n.getContentDescription())
                    .append("|").append(n.getViewIdResourceName()).append("] ");
        }
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), sb, cnt);
    }

    private void showCover() {
        if (cover != null) return;
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xFF0E1116);
        WindowManager.LayoutParams wp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.OPAQUE);
        try {
            wm.addView(f, wp);
            cover = f;
        } catch (Exception ignored) {
        }
    }

    private void hideCover() {
        if (cover != null) {
            try {
                wm.removeView(cover);
            } catch (Exception ignored) {
            }
            cover = null;
        }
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
        instance = null;
        hideCover();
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
