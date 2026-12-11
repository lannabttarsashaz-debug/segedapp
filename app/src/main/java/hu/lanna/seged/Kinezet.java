package hu.lanna.seged;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;

/** Közös színek, méretek. */
final class Kinezet {
    private Kinezet() {}
    static final int LILA = Color.parseColor("#6B4FA0");
    static final int SOTET = Color.parseColor("#2B2238");
    static final int SZURKE = Color.parseColor("#7A7186");
    static final int VONAL = Color.parseColor("#ECE7F3");
    static final int SARGA = Color.parseColor("#F2B705");

    static int dp(Context c, float d) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, d, c.getResources().getDisplayMetrics());
    }

    static GradientDrawable kor(int szin) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(szin);
        return g;
    }

    static String datum(String s) {
        // "2026-12-07 08:41:04" -> "12.07. 08:41", ma -> "08:41"
        if (s == null || s.length() < 16) return s == null ? "" : s;
        String ma = Tar.most().substring(0, 10);
        if (s.startsWith(ma)) return s.substring(11, 16);
        return s.substring(5, 7) + "." + s.substring(8, 10) + ". " + s.substring(11, 16);
    }
}
