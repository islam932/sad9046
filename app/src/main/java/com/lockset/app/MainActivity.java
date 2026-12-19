package com.lockset.app;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private boolean authed = false;
    private String firstPin = null;
    private FrameLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0E1116);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Prefs.hasPin(this)) showCreate();
        else if (!authed) showGate();
        else showMain();
    }

    @Override
    protected void onStop() {
        super.onStop();
        authed = false;
    }

    private void showCreate() {
        firstPin = null;
        root.removeAllViews();
        final PinPad[] pad = new PinPad[1];
        pad[0] = new PinPad(this, "اختار رقم سري (4 لـ 8 أرقام) ثم اضغط ✓", 0, null,
                new PinPad.Listener() {
                    @Override
                    public void onPin(String p) {
                        if (p.length() < 4) { pad[0].error("لازم 4 أرقام على الأقل"); return; }
                        if (firstPin == null) {
                            firstPin = p;
                            pad[0].reset("اكتب الرقم تاني للتأكيد ثم ✓");
                        } else if (firstPin.equals(p)) {
                            Prefs.setPin(MainActivity.this, p);
                            authed = true;
                            showMain();
                        } else {
                            firstPin = null;
                            pad[0].error("مش متطابق، ابدأ من الأول");
                        }
                    }
                    @Override
                    public void onCancel() { finish(); }
                });
        root.addView(pad[0], new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    private void showGate() {
        root.removeAllViews();
        final PinPad[] pad = new PinPad[1];
        pad[0] = new PinPad(this, "اكتب الرقم السري", Prefs.pinLen(this), "إغلاق",
                new PinPad.Listener() {
                    @Override
                    public void onPin(String p) {
                        if (Prefs.check(MainActivity.this, p)) { authed = true; showMain(); }
                        else pad[0].error("الرقم غلط");
                    }
                    @Override
                    public void onCancel() { finish(); }
                });
        root.addView(pad[0], new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    private void showMain() {
        root.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(32), dp(20), dp(32));
        sv.addView(col);
        root.addView(sv);

        col.addView(tv("قفل الإعدادات", 24, Color.WHITE));

        // ---------- الوضع A ----------
        col.addView(tv("\nالوضع A: خدمة إمكانية الوصول (بدون adb)", 18, 0xFF7CC4FF));
        boolean acc = accEnabled();
        col.addView(tv(acc ? "الحالة: شغّال ✅" : "الحالة: مش مفعّل ❌", 16, Color.WHITE));
        col.addView(btn("افتح إعدادات إمكانية الوصول", () ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        col.addView(tv("فعّل خدمة «قفل الإعدادات» من هناك. وخلّي البطارية للتطبيق دا «غير مقيّدة».", 14, 0xFF9AA4B2));

        // ---------- الوضع B ----------
        col.addView(tv("\nالوضع B: Device Owner (صفر فجوة فعليًا)", 18, 0xFF7CC4FF));
        boolean owner = Locker.isOwner(this);
        col.addView(tv(owner ? "الحالة: التطبيق Device Owner ✅" : "الحالة: مش Device Owner ❌",
                16, Color.WHITE));
        if (!owner) {
            col.addView(tv("التفعيل من الموبايل نفسه (محتاج أندرويد 11 أو أحدث وواي فاي):\n"
                    + "1) شيل حسابات جوجل وسامسونج مؤقتًا من الإعدادات ← الحسابات، وشيل Secure Folder لو موجود.\n"
                    + "2) نزّل تطبيق LADB.\n"
                    + "3) فعّل خيارات المطور ثم Wireless debugging.\n"
                    + "4) في LADB اعمل Pair بالكود، وبعدين الصق الأمر ونفّذه.\n"
                    + "5) لو ظهر Success ارجع هنا وهتلاقي الحالة اتغيرت.\n"
                    + "ملحوظة: اعمل الخطوات دي قبل ما تفعّل الوضع A، عشان شاشة الرقم السري مش تظهر فوق الإعدادات.",
                    14, 0xFF9AA4B2));
            col.addView(tv("الأمر:\nadb shell dpm set-device-owner com.lockset.app/.AdminReceiver\n(في LADB اكتب من غير كلمة adb: dpm set-device-owner com.lockset.app/.AdminReceiver)",
                    13, Color.WHITE));
            col.addView(btn("انسخ الأمر", () -> {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("cmd",
                        "dpm set-device-owner com.lockset.app/.AdminReceiver"));
                toast("اتنسخ");
            }));
            col.addView(btn("افتح خيارات المطور", () -> {
                try {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                } catch (Exception e) {
                    toast("فعّل خيارات المطور من: عن الهاتف ← معلومات البرنامج ← اضغط رقم الإصدار 7 مرات");
                }
            }));
        }
        if (owner) {
            col.addView(btn("قفل الإعدادات بالكامل الآن (إخفاء)", () -> {
                Prefs.setModeB(this, true);
                boolean ok = Locker.lock(this, true);
                toast(ok ? "الإعدادات اتقفلت" : "ماقدرش يقفلها على الجهاز دا");
            }));
            col.addView(btn("افتح الإعدادات 5 دقايق", () -> {
                Locker.lock(this, false);
                Locker.scheduleRelock(this, 5 * 60 * 1000L);
                Intent i = new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(i); } catch (Exception e) { toast("مقدرتش أفتحها"); }
            }));
            col.addView(btn("إلغاء Device Owner وفك كل حاجة", () -> {
                Prefs.setModeB(this, false);
                Locker.lock(this, false);
                try {
                    ((DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE))
                            .clearDeviceOwnerApp(getPackageName());
                } catch (Exception ignored) {}
                toast("تم");
                showMain();
            }));
        }

        col.addView(tv("\nأدوات", 18, 0xFF7CC4FF));
        col.addView(btn("التنظيف التلقائي للتطبيقات الحديثة: "
                + (Prefs.autoClean(this) ? "شغّال" : "مقفول") + " (اضغط للتبديل)", () -> {
            Prefs.setAutoClean(this, !Prefs.autoClean(this));
            showMain();
        }));
        col.addView(btn("امسح التطبيقات الحديثة الآن (تجربة)", () -> {
            if (LockService.instance == null) toast("فعّل الخدمة الأول");
            else LockService.instance.manualCleanup();
        }));
        col.addView(btn("تشخيص: آخر النوافذ اللي اتفتحت", () ->
                new android.app.AlertDialog.Builder(this)
                        .setTitle("آخر النوافذ")
                        .setMessage(LockService.dump())
                        .setPositiveButton("تمام", null).show()));
        col.addView(tv("\n", 8, Color.WHITE));
        col.addView(btn("غيّر الرقم السري", () -> {
            authed = false;
            // نمسح الرقم القديم بعد ما اتأكدنا إنه هو صاحبه (دخل بالفعل)
            showChange();
        }));
    }

    private void showChange() {
        firstPin = null;
        root.removeAllViews();
        final PinPad[] pad = new PinPad[1];
        pad[0] = new PinPad(this, "اكتب الرقم السري الجديد ثم ✓", 0, "إلغاء",
                new PinPad.Listener() {
                    @Override
                    public void onPin(String p) {
                        if (p.length() < 4) { pad[0].error("لازم 4 أرقام على الأقل"); return; }
                        if (firstPin == null) {
                            firstPin = p;
                            pad[0].reset("اكتبه تاني للتأكيد ثم ✓");
                        } else if (firstPin.equals(p)) {
                            Prefs.setPin(MainActivity.this, p);
                            authed = true;
                            showMain();
                        } else {
                            firstPin = null;
                            pad[0].error("مش متطابق، ابدأ من الأول");
                        }
                    }
                    @Override
                    public void onCancel() { authed = true; showMain(); }
                });
        root.addView(pad[0], new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    private boolean accEnabled() {
        String s = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (s == null) return false;
        ComponentName cn = new ComponentName(this, LockService.class);
        return s.contains(cn.flattenToString()) || s.contains(cn.flattenToShortString());
    }

    private TextView tv(String t, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setPadding(0, dp(6), 0, dp(6));
        return v;
    }

    private Button btn(String t, Runnable r) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setOnClickListener((View v) -> r.run());
        return b;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
