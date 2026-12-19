package com.lockset.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class PinPad extends LinearLayout {
    interface Listener {
        void onPin(String pin);
        void onCancel();
    }

    private final StringBuilder buf = new StringBuilder();
    private final TextView title;
    private final TextView dots;
    private final int autoLen;
    private final Listener listener;
    private String baseTitle;

    PinPad(Context c, String titleText, int autoLen, String cancelText, Listener l) {
        super(c);
        this.autoLen = autoLen;
        this.listener = l;
        this.baseTitle = titleText;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(dp(24), dp(24), dp(24), dp(24));

        title = new TextView(c);
        title.setText(titleText);
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        addView(title, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        dots = new TextView(c);
        dots.setTextColor(Color.WHITE);
        dots.setTextSize(30);
        dots.setGravity(Gravity.CENTER);
        dots.setMinHeight(dp(64));
        addView(dots, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", "✓"}};
        for (String[] row : rows) {
            LinearLayout r = new LinearLayout(c);
            r.setOrientation(HORIZONTAL);
            for (final String k : row) {
                r.addView(key(k));
            }
            addView(r, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }

        if (cancelText != null) {
            TextView cancel = new TextView(c);
            cancel.setText(cancelText);
            cancel.setTextColor(0xFF9AA4B2);
            cancel.setTextSize(18);
            cancel.setGravity(Gravity.CENTER);
            cancel.setPadding(dp(16), dp(16), dp(16), dp(16));
            cancel.setOnClickListener(v -> listener.onCancel());
            addView(cancel, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        refresh();
    }

    private View key(final String t) {
        TextView v = new TextView(getContext());
        v.setText(t);
        v.setTextSize(24);
        v.setTextColor(Color.WHITE);
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF2A2F3A);
        g.setCornerRadius(dp(16));
        v.setBackground(g);
        LayoutParams p = new LayoutParams(0, dp(64), 1f);
        p.setMargins(dp(6), dp(6), dp(6), dp(6));
        v.setLayoutParams(p);
        v.setClickable(true);
        v.setOnClickListener(x -> press(t));
        return v;
    }

    private void press(String k) {
        title.setText(baseTitle);
        title.setTextColor(Color.WHITE);
        if (k.equals("⌫")) {
            if (buf.length() > 0) buf.deleteCharAt(buf.length() - 1);
            refresh();
        } else if (k.equals("✓")) {
            if (buf.length() > 0) listener.onPin(buf.toString());
        } else {
            if (buf.length() < 8) buf.append(k);
            refresh();
            if (autoLen > 0 && buf.length() == autoLen) listener.onPin(buf.toString());
        }
    }

    private void refresh() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < buf.length(); i++) sb.append("● ");
        dots.setText(sb.toString().trim());
    }

    void reset(String newTitle) {
        baseTitle = newTitle;
        title.setText(newTitle);
        title.setTextColor(Color.WHITE);
        buf.setLength(0);
        refresh();
    }

    void error(String msg) {
        buf.setLength(0);
        refresh();
        title.setText(msg);
        title.setTextColor(0xFFFF6B6B);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
