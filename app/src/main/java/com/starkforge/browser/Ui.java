package com.starkforge.browser;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Toast;

/** Ortak arayuz yardimcilari. */
final class Ui {
    static final int BG = 0xFF000000, PANEL = 0xFF121216, FIELD = 0xFF1C1C22, TEXT = 0xFFF2F2F4, DIM = 0xFF9A9AA5;

    interface Text { void done(String... values); }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(Context c, int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        return g;
    }

    static ImageButton icon(Context c, int res, String label, View.OnClickListener l) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(res);
        b.setContentDescription(label);
        android.util.TypedValue v = new android.util.TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, v, true);
        b.setBackgroundResource(v.resourceId);
        b.setOnClickListener(l);
        return b;
    }

    static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    /** Bir ya da daha fazla metin kutulu pencere. */
    static void ask(Context c, String title, String[] hints, String[] values, Text ok) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 20), dp(c, 8), dp(c, 20), 0);
        final EditText[] fields = new EditText[hints.length];
        for (int i = 0; i < hints.length; i++) {
            fields[i] = new EditText(c);
            fields[i].setHint(hints[i]);
            fields[i].setSingleLine(true);
            if (values != null) fields[i].setText(values[i]);
            box.addView(fields[i]);
        }
        new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Tamam", (d, w) -> {
                    String[] out = new String[fields.length];
                    for (int i = 0; i < out.length; i++) out[i] = fields[i].getText().toString().trim();
                    ok.done(out);
                }).show();
    }
}
