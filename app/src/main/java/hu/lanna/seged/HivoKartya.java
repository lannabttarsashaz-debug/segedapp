package hu.lanna.seged;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Kártya a hívásképernyő tetején: ki hív, miről volt szó utoljára (jegyzetek), utolsó e-mailek, egyenleg.
 * Rábökve a tulajdonosi kártya nyílik meg; oldalra húzva eltűnik; a hívás végén magától eltűnik.
 */
final class HivoKartya {
    private HivoKartya() {}

    private static final int SOTET = 0xFF261638, SZURKE = 0xFF6E6080, PIROS = 0xFF9B1C3A, KONTUR = 0xFF9F8BBE;
    private static View nezet;
    private static final Handler fo = new Handler(Looper.getMainLooper());

    static void mutat(Context c, String szam) {
        if (!Settings.canDrawOverlays(c)) return;
        Hivo h;
        try { h = Hivo.keres(c, szam); } catch (Exception e) { return; }
        if (h == null) return;
        elrejt(c);
        int w = c.getResources().getDisplayMetrics().widthPixels;
        Typeface serif;
        try { serif = c.getResources().getFont(R.font.csempe_betu); } catch (Exception e) { serif = Typeface.SERIF; }

        LinearLayout k = new LinearLayout(c);
        k.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(w * 0.045f);
        k.setPadding(p, Math.round(p * 0.8f), p, p);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFEDE6F3);
        g.setCornerRadius(w * 0.045f);
        g.setStroke(Math.max(2, Math.round(w * 0.003f)), KONTUR);
        k.setBackground(g);
        k.setElevation(w * 0.02f);

        k.addView(szoveg(c, h.nev.isEmpty() ? h.haz : h.nev, serif, SOTET, w * 0.05f, 1));
        String al = h.nev.isEmpty() ? "" : h.haz;
        if (!h.hely.isEmpty()) al += (al.isEmpty() ? "" : " · ") + h.hely;
        if (!al.isEmpty()) k.addView(szoveg(c, al, null, SZURKE, w * 0.032f, 1));
        if (h.egyenleg != null && h.egyenleg < -0.5) {
            TextView e = szoveg(c, "Tartozás: " + ft(-h.egyenleg), Typeface.create("sans-serif-medium", Typeface.NORMAL), PIROS, w * 0.035f, 1);
            e.setPadding(0, Math.round(w * 0.012f), 0, 0);
            k.addView(e);
        }
        if (!h.jegyzetek.isEmpty()) {
            k.addView(cimke(c, "Utoljára", w));
            for (JSONObject j : h.jegyzetek) {
                String sz = j.optString("szoveg").trim();
                String cim = Tar.cim(sz);
                String test = sz.indexOf('\n') >= 0 ? sz.substring(sz.indexOf('\n') + 1).replaceAll("\\s*\\n\\s*", " ").trim() : "";
                TextView t = szoveg(c, Kinezet.datum(j.optString("modositva")) + " · " + cim, Typeface.create("sans-serif-medium", Typeface.NORMAL), SOTET, w * 0.034f, 1);
                t.setPadding(0, Math.round(w * 0.01f), 0, 0);
                k.addView(t);
                if (!test.isEmpty()) k.addView(szoveg(c, test, null, SZURKE, w * 0.032f, 2));
            }
        }
        LinearLayout levelek = new LinearLayout(c);
        levelek.setOrientation(LinearLayout.VERTICAL);
        k.addView(levelek);

        // oldalra húzás = eltűnik; koppintás = tulajdonosi kártya
        final float[] x0 = {0};
        k.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: x0[0] = ev.getRawX(); return true;
                case MotionEvent.ACTION_MOVE: v.setTranslationX(ev.getRawX() - x0[0]); v.setAlpha(1f - Math.min(0.8f, Math.abs(ev.getRawX() - x0[0]) / w)); return true;
                case MotionEvent.ACTION_UP:
                    float d = ev.getRawX() - x0[0];
                    if (Math.abs(d) > w * 0.25f) { elrejt(c); return true; }
                    v.setTranslationX(0); v.setAlpha(1f);
                    if (Math.abs(d) < w * 0.03f) megnyit(c, h);
                    return true;
                default: v.setTranslationX(0); v.setAlpha(1f); return true;
            }
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        lp.horizontalMargin = 0.03f;
        lp.y = Math.round(w * 0.12f);
        try {
            ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).addView(k, lp);
            nezet = k;
        } catch (Exception e) { return; }

        if (!h.emailek.isEmpty()) {
            final View sajat = k;
            new Thread(() -> {
                try {
                    JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_utolso_levelek").put("cimek", new JSONArray(h.emailek)));
                    JSONArray l = v.optJSONArray("levelek");
                    if (l == null || l.length() == 0) return;
                    fo.post(() -> {
                        if (nezet != sajat) return;
                        levelek.addView(cimke(c, "E-mail", w));
                        for (int i = 0; i < l.length(); i++) {
                            JSONObject m = l.optJSONObject(i);
                            String d = m.optString("datum");
                            String ds = d.length() >= 10 ? d.substring(5, 7) + "." + d.substring(8, 10) + ". " : "";
                            TextView t = szoveg(c, ds + (m.optBoolean("tole") ? "← " : "→ ") + m.optString("targy"), null, SOTET, w * 0.033f, 1);
                            t.setPadding(0, Math.round(w * 0.008f), 0, 0);
                            levelek.addView(t);
                        }
                    });
                } catch (Exception ignored) { }
            }).start();
        }
    }

    static void elrejt(Context c) {
        if (nezet == null) return;
        try { ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).removeView(nezet); } catch (Exception ignored) { }
        nezet = null;
    }

    private static void megnyit(Context c, Hivo h) {
        Intent i = new Intent(c, TulajdonosokActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!h.albId.isEmpty()) i.putExtra("haz", h.haz).putExtra("alb", h.albId);
        try { c.startActivity(i); } catch (Exception ignored) { }
        elrejt(c);
    }

    private static TextView cimke(Context c, String s, int w) {
        TextView t = szoveg(c, s, null, SZURKE, w * 0.028f, 1);
        t.setPadding(0, Math.round(w * 0.028f), 0, 0);
        t.setAllCaps(true);
        t.setLetterSpacing(0.06f);
        return t;
    }

    private static TextView szoveg(Context c, String s, Typeface tf, int szin, float px, int sorok) {
        TextView t = new TextView(c);
        t.setText(s);
        if (tf != null) t.setTypeface(tf);
        t.setTextColor(szin);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        t.setMaxLines(sorok);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private static String ft(double v) {
        return NumberFormat.getIntegerInstance(new Locale("hu", "HU")).format(Math.round(v)) + " Ft";
    }
}
