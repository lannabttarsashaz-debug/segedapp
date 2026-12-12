package hu.lanna.seged;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A jegyzet-képernyők közös kerete Kira terve szerint: lila háttér a "Jegyzet" felirattal és a ceruzával,
 * bal fent vissza-nyíl, rajta a jegyzetlap (papír), alul a lap sávja a gombokkal.
 * Minden méret a képernyő szélességéhez van mérve (a papírkép pontjaiban, PAPIR_SZEL = 1061).
 */
final class Lap {

    static final int HATTER_SZIN = 0xFF0D011E;
    static final int VONAL_SZIN = 0xFFCDBFDC;
    static final int SOTET_SZOVEG = 0xFF261638;

    // Papírkép pontjai (1061 széles)
    private static final float PAPIR_SZEL = 1061f, PAPIR_MAG = 1482f;
    private static final int SZELET_FENT = 250, SZELET_LENT = 1250; // e kettő közt nyúlik a lap
    private static final float TART_BAL = 136, TART_JOBB = 61, TART_FENT = 95, TART_LENT = 206;
    private static final float SAV_BAL = 70, SAV_JOBB = 61, SAV_LENT = 22, SAV_MAG = 162;

    final FrameLayout gyoker;
    final FrameLayout tartalom;   // a lap írható/listázó része
    final LinearLayout sav;       // a lap alsó sávja (gombok)
    final float k;                // képpont / papírpont
    final int w;

    Lap(Activity a, Runnable vissza) {
        a.getWindow().setStatusBarColor(0xFF0F0124);
        a.getWindow().setNavigationBarColor(HATTER_SZIN);
        w = a.getResources().getDisplayMetrics().widthPixels;
        k = w / PAPIR_SZEL;

        gyoker = new FrameLayout(a);
        gyoker.setBackgroundColor(HATTER_SZIN);

        gyoker.setBackground(new Hatter(a, R.drawable.jegyzet_hatter, 450));

        ImageView nyil = new ImageView(a);
        nyil.setImageResource(R.drawable.ikon_vissza);
        int ny = Math.round(w * 0.11f), np = Math.round(w * 0.025f);
        nyil.setPadding(np, np, np, np);
        nyil.setOnClickListener(v -> vissza.run());
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(ny, ny, Gravity.TOP | Gravity.START);
        nlp.leftMargin = Math.round(w * 0.06f);
        nlp.topMargin = Math.round(w * 0.025f);
        gyoker.addView(nyil, nlp);

        FrameLayout papir = new FrameLayout(a);
        papir.setBackground(new Papir(a));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -1);
        plp.topMargin = Math.round(w * 0.29f);
        plp.bottomMargin = Math.round(w * 0.013f);
        gyoker.addView(papir, plp);

        tartalom = new FrameLayout(a);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -1);
        tlp.setMargins(Math.round(TART_BAL * k), Math.round(TART_FENT * k), Math.round(TART_JOBB * k), Math.round(TART_LENT * k));
        papir.addView(tartalom, tlp);

        sav = new LinearLayout(a);
        sav.setOrientation(LinearLayout.HORIZONTAL);
        sav.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, Math.round(SAV_MAG * k), Gravity.BOTTOM);
        slp.setMargins(Math.round(SAV_BAL * k), 0, Math.round(SAV_JOBB * k), Math.round(SAV_LENT * k));
        papir.addView(sav, slp);
    }

    /** A sáv gombjainak magassága. */
    int gombMag() { return Math.round(w * 0.08f); }

    /** Körvonalas gomb (mint a "Ház ⌄"). */
    TextView kontur(Context c, String szoveg, boolean nyilLe) {
        TextView t = gomb(c, szoveg, 0xFF3A2752);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(gombMag() / 2f);
        g.setStroke(Math.max(2, Math.round(w * 0.0022f)), 0xFF9F8BBE);
        g.setColor(0x14FFFFFF);
        t.setBackground(g);
        if (nyilLe) {
            Drawable d = c.getDrawable(R.drawable.ikon_le);
            int m = Math.round(w * 0.042f);
            d.setBounds(0, 0, m, m);
            t.setCompoundDrawables(null, null, d, null);
            t.setCompoundDrawablePadding(Math.round(w * 0.02f));
        }
        return t;
    }

    /** Sötét, teli gomb (mint a "Mentés"). */
    TextView sotet(Context c, String szoveg) {
        TextView t = gomb(c, szoveg, 0xFFF3ECFA);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A1046, 0xFF16052B});
        g.setCornerRadius(gombMag() / 2.3f);
        t.setBackground(g);
        t.setElevation(w * 0.006f);
        return t;
    }

    private TextView gomb(Context c, String szoveg, int szin) {
        TextView t = new TextView(c);
        t.setText(szoveg);
        t.setTextColor(szin);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.04f);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        int p = Math.round(w * 0.045f);
        t.setPadding(p, 0, p, 0);
        return t;
    }

    LinearLayout.LayoutParams gombHely(boolean balRes) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, gombMag());
        if (balRes) lp.leftMargin = Math.round(w * 0.033f);
        return lp;
    }

    ImageView ikon(Context c, int res, View.OnClickListener katt) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        int p = Math.round(w * 0.022f);
        i.setPadding(p, p, p, p);
        i.setOnClickListener(katt);
        return i;
    }

    LinearLayout.LayoutParams ikonHely() {
        int m = Math.round(w * 0.11f);
        return new LinearLayout.LayoutParams(m, m);
    }

    /** Háttérkép: a teteje (felirat, ceruza) arányosan, az alsó, egyszínű része nyúlik a képernyő aljáig. */
    static final class Hatter extends Drawable {
        private final Bitmap kep;
        private final int fix;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);

        Hatter(Context c, int res, int fixPont) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            kep = BitmapFactory.decodeResource(c.getResources(), res, o);
            fix = fixPont;
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float s = b.width() / (float) kep.getWidth();
            int fent = Math.round(fix * s);
            int maradek = Math.max(Math.round((kep.getHeight() - fix) * s), b.height() - fent);
            c.drawBitmap(kep, new Rect(0, 0, kep.getWidth(), fix), new Rect(b.left, b.top, b.right, b.top + fent), p);
            c.drawBitmap(kep, new Rect(0, fix, kep.getWidth(), kep.getHeight()), new Rect(b.left, b.top + fent, b.right, b.top + fent + maradek), p);
        }

        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** A papírkép három szeletben: a teteje és az alja arányosan, a közepe nyúlik (a lap bármilyen magas lehet). */
    private static final class Papir extends Drawable {
        private final Bitmap kep;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

        Papir(Context c) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            kep = BitmapFactory.decodeResource(c.getResources(), R.drawable.papir, o);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float s = b.width() / (float) kep.getWidth();
            int fent = Math.round(SZELET_FENT * s);
            int lent = Math.round((kep.getHeight() - SZELET_LENT) * s);
            int kozep = Math.max(0, b.height() - fent - lent);
            c.drawBitmap(kep, new Rect(0, 0, kep.getWidth(), SZELET_FENT), new Rect(b.left, b.top, b.right, b.top + fent), p);
            c.drawBitmap(kep, new Rect(0, SZELET_FENT, kep.getWidth(), SZELET_LENT), new Rect(b.left, b.top + fent, b.right, b.top + fent + kozep), p);
            c.drawBitmap(kep, new Rect(0, SZELET_LENT, kep.getWidth(), kep.getHeight()), new Rect(b.left, b.top + fent + kozep, b.right, b.top + fent + kozep + lent), p);
        }

        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
