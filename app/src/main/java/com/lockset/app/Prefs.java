package com.lockset.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.security.MessageDigest;
import java.security.SecureRandom;

final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("lockset", Context.MODE_PRIVATE);
    }

    static boolean hasPin(Context c) { return sp(c).contains("hash"); }

    static int pinLen(Context c) { return sp(c).getInt("len", 4); }

    static void setPin(Context c, String pin) {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        String salt = hex(b);
        sp(c).edit().putString("salt", salt).putString("hash", hash(salt, pin))
                .putInt("len", pin.length()).apply();
    }

    static boolean check(Context c, String pin) {
        SharedPreferences s = sp(c);
        String salt = s.getString("salt", "");
        String h = s.getString("hash", "");
        return MessageDigest.isEqual(hash(salt, pin).getBytes(), h.getBytes());
    }

    static boolean autoClean(Context c) { return sp(c).getBoolean("autoClean", true); }

    static void setAutoClean(Context c, boolean v) { sp(c).edit().putBoolean("autoClean", v).apply(); }

    static boolean modeB(Context c) { return sp(c).getBoolean("modeB", false); }

    static void setModeB(Context c, boolean v) { sp(c).edit().putBoolean("modeB", v).apply(); }

    private static String hash(String salt, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest((salt + pin).getBytes("UTF-8")));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
