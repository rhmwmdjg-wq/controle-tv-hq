package br.ruanp.scanner;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.widget.TextView;

public class Ui {
    public static final int BLUE = 0xFF1565C0;
    public static final int BLUE_DARK = 0xFF0D47A1;
    public static final int ORANGE = 0xFFFF6D00;
    public static final int BG = 0xFFF3F6FB;
    public static final int TEXT = 0xFF1B2430;
    public static final int MUTED = 0xFF6B7685;
    public static final int RED = 0xFFC62828;

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static TextView button(Context c, String label, int bg, int fg) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextColor(fg);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        int ph = dp(c, 14), pv = dp(c, 10);
        b.setPadding(ph, pv, ph, pv);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), round(c, bg, 22), null));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    public static TextView text(Context c, String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static int alpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }
}
