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
        LinearLayout megj = new LinearLayout(c);
        megj.setOrientation(LinearLayout.VERTICAL);
        k.addView(megj);
        megjRajz(c, megj, h, w);
        if (h.egyenleg != null && h.egyenleg < -0.5) {
            TextView e = szoveg(c, "Tartozás: " + ft(-h.egyenleg), Typeface.create("sans-serif-medium", Typeface.NORMAL), PIROS, w * 0.035f, 1);
            e.setPadding(0, Math.round(w * 0.012f), 0, 0);
            k.addView(e);
        }
        LinearLayout jegyzetek = new LinearLayout(c);
        jegyzetek.setOrientation(LinearLayout.VERTICAL);
        k.addView(jegyzetek);
        jegyzetRajz(c, jegyzetek, h, w);
        LinearLayout levelek = new LinearLayout(c);
        levelek.setOrientation(LinearLayout.VERTICAL);
        k.addView(levelek);

        // hosszú jegyzeteknél a kártyán belül görget, hogy a hívásgombokat ne takarja el
        int magMax = Math.round(c.getResources().getDisplayMetrics().heightPixels * 0.55f);
        Gorgeto gorg = new Gorgeto(c, magMax, w, () -> elrejt(c), () -> megnyit(c, h));
        gorg.setBackground(g);
        gorg.setElevation(w * 0.02f);
        gorg.setClipToOutline(true);
        gorg.setVerticalScrollBarEnabled(false);
        gorg.setOverScrollMode(View.OVER_SCROLL_NEVER);
        k.setBackground(null);
        k.setElevation(0);
        gorg.addView(k);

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
            ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).addView(gorg, lp);
            nezet = gorg;
        } catch (Exception e) { return; }

        final View sajat = gorg;
        // a legfrissebb jegyzetek a szerverről (ha az appot rég nem nyitották meg)
        new Thread(() -> {
            try {
                try { TulMegj.frissit(c); } catch (Exception ignored) { }
                try { Szinkron.letolt(c); } catch (Exception ignored) { }
                Hivo uj = Hivo.keres(c, szam);
                if (uj != null) fo.post(() -> { if (nezet == sajat) { megjRajz(c, megj, uj, w); jegyzetRajz(c, jegyzetek, uj, w); } });
            } catch (Exception ignored) { }
        }).start();
        if (!h.emailek.isEmpty()) {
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

    /** A tulajdonosi megjegyzések a név alatt legfelül: dátum + 3 sor; koppintásra ott helyben lenyílik (Kira 2026-12-16). */
    private static final java.util.List<TextView> MEGJ_SZOVEG = new java.util.ArrayList<>();

    private static void megjRajz(Context c, LinearLayout hova, Hivo h, int w) {
        hova.removeAllViews();
        MEGJ_SZOVEG.clear();
        if (h.megjek.isEmpty()) return;
        hova.addView(cimke(c, h.megjek.size() > 1 ? "Megjegyzések" : "Megjegyzés", w));
        for (JSONObject x : h.megjek) {
            TextView d = szoveg(c, (x.optBoolean("rogzitve") ? "📌 " : "") + TulMegj.datum(x.optString("letrehozva")), null, SZURKE, w * 0.028f, 1);
            d.setPadding(0, Math.round(w * 0.014f), 0, 0);
            hova.addView(d);
            TextView t = szoveg(c, x.optString("szoveg").trim(), null, SOTET, w * 0.035f, 3);
            t.setTag(Boolean.FALSE);
            hova.addView(t);
            MEGJ_SZOVEG.add(t);
        }
    }

    /** Ha a koppintás egy megjegyzésre esett, az lenyílik / visszacsukódik; true = elintézve. */
    private static boolean megjKoppant(float rx, float ry) {
        android.graphics.Rect r = new android.graphics.Rect();
        for (TextView t : MEGJ_SZOVEG) {
            if (!t.getGlobalVisibleRect(r)) continue;
            r.top -= t.getLineHeight(); // a dátumsor is számít
            if (!r.contains(Math.round(rx), Math.round(ry))) continue;
            boolean ny = !(Boolean) t.getTag();
            t.setTag(ny);
            t.setMaxLines(ny ? Integer.MAX_VALUE : 3);
            return true;
        }
        return false;
    }

    /** „Utoljára”: a jegyzetek teljes szövege, fölötte a típusa (hívás / e-mail) és a dátuma. */
    private static void jegyzetRajz(Context c, LinearLayout hova, Hivo h, int w) {
        hova.removeAllViews();
        if (h.jegyzetek.isEmpty()) return;
        hova.addView(cimke(c, "Utoljára", w));
        Typeface kozep = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        for (JSONObject j : h.jegyzetek) {
            String sz = j.optString("szoveg").trim();
            String cim = Tar.cim(sz);
            String test = sz.indexOf('\n') >= 0 ? sz.substring(sz.indexOf('\n') + 1).trim() : "";
            String tipus = j.optString("tipus");
            String fej = ("hivas".equals(tipus) ? "📞 Hívás · " : "email".equals(tipus) ? "✉ E-mail · " : "")
                    + Kinezet.datum(j.optString("modositva"));
            TextView f = szoveg(c, fej, null, SZURKE, w * 0.03f, 1);
            f.setPadding(0, Math.round(w * 0.018f), 0, 0);
            hova.addView(f);
            if (!cim.isEmpty()) hova.addView(szoveg(c, cim, kozep, SOTET, w * 0.036f, Integer.MAX_VALUE));
            if (!test.isEmpty()) hova.addView(szoveg(c, test, null, SOTET, w * 0.034f, Integer.MAX_VALUE));
        }
    }

    /**
     * A kártya kerete: függőlegesen görget (legfeljebb magMax magas), oldalra húzva eltűnik,
     * koppintásra megnyitja a tulajdonosi kártyát.
     */
    private static final class Gorgeto extends android.widget.ScrollView {
        private final int magMax, w, kuszob;
        private final Runnable eltuntet, koppintas;
        private float x0, y0;
        private boolean oldalra, mozdult;

        Gorgeto(Context c, int magMax, int w, Runnable eltuntet, Runnable koppintas) {
            super(c);
            this.magMax = magMax;
            this.w = w;
            this.eltuntet = eltuntet;
            this.koppintas = koppintas;
            kuszob = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            super.onMeasure(ws, MeasureSpec.makeMeasureSpec(magMax, MeasureSpec.AT_MOST));
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            float dx = ev.getRawX() - x0, dy = ev.getRawY() - y0;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = ev.getRawX(); y0 = ev.getRawY(); oldalra = false; mozdult = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(dx) > kuszob || Math.abs(dy) > kuszob) mozdult = true;
                    if (!oldalra && Math.abs(dx) > kuszob && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                        oldalra = true;
                        MotionEvent m = MotionEvent.obtain(ev);
                        m.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(m);
                        m.recycle();
                    }
                    if (oldalra) {
                        setTranslationX(dx);
                        setAlpha(1f - Math.min(0.8f, Math.abs(dx) / w));
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (oldalra) {
                        if (Math.abs(dx) > w * 0.25f) eltuntet.run();
                        else { setTranslationX(0); setAlpha(1f); }
                        return true;
                    }
                    if (!mozdult) { super.dispatchTouchEvent(ev); if (!megjKoppant(ev.getRawX(), ev.getRawY())) koppintas.run(); return true; }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    setTranslationX(0); setAlpha(1f);
                    break;
            }
            return super.dispatchTouchEvent(ev);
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
