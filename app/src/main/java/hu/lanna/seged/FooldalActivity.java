package hu.lanna.seged;

import android.app.Activity;
import android.content.Intent;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Főoldal: Kira terve szerint (lila háttér, fent "L'ANNA", alatta csempék).
 * A csempék Kira saját képei (res/drawable-nodpi), a felirat a képre kerül.
 * Új funkció = új sor a CSEMPEK listában.
 */
public class FooldalActivity extends Activity {

    /** Csempe: kép, felirat, megnyitandó képernyő. */
    private static final Object[][] CSEMPEK = {
            {R.drawable.csempe_jegyzet, "Jegyzet", JegyzetekActivity.class},
            {R.drawable.csempe_szamla, "Számlafotó", SzamlaActivity.class},
            {R.drawable.csempe_tulajdonos, "Tulajdonosi\nadatok", TulajdonosokActivity.class},
            {R.drawable.csempe_konyveles, "Könyvelés", KonyvelesActivity.class},
    };

    // Arányok Kira mintaképéből (a képernyő szélességéhez mérve).
    private static final float CIM_FENT = 0.098f, CIM_BAL = 0.072f, CIM_SZEL = 0.311f;
    private static final float CSEMPE_FENT = 0.365f, CSEMPE_KOZ = 0.022f, OLDAL = 0.0145f;
    private static final float SKALA = 0.78f; // a csempék mérete a teljes szélességhez képest (Kira: kisebb, arányosan)
    private static final float FELIRAT_BAL = 0.407f, FELIRAT_SZEL = 0.413f; // a csempéhez mérve ("Számlafotó" szélessége)

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        KepWidget.mindFrissit(this);
        ReggelSzolgalat.indit(this);
        getWindow().setStatusBarColor(0xFF10042A);
        getWindow().setNavigationBarColor(0xFF0E0322);

        int w = getResources().getDisplayMetrics().widthPixels;

        FrameLayout gyoker = new FrameLayout(this);
        ImageView hatter = new ImageView(this);
        hatter.setImageResource(R.drawable.fo_hatter);
        hatter.setScaleType(ImageView.ScaleType.CENTER_CROP);
        gyoker.addView(hatter, new FrameLayout.LayoutParams(-1, -1));

        ScrollView gorgo = new ScrollView(this);
        gorgo.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        int oldal = Math.round(w * OLDAL);
        lista.setPadding(oldal, 0, oldal, Math.round(w * CSEMPE_KOZ));
        gorgo.addView(lista, new ScrollView.LayoutParams(-1, -2));
        gyoker.addView(gorgo, new FrameLayout.LayoutParams(-1, -1));

        // Cím
        Typeface cimBetu = getResources().getFont(R.font.cim_betu);
        TextView cim = new TextView(this);
        cim.setText("L’ANNA");
        cim.setTypeface(cimBetu);
        cim.setIncludeFontPadding(false);
        cim.setTextSize(TypedValue.COMPLEX_UNIT_PX, meretSzelesseghez("L’ANNA", cimBetu, w * CIM_SZEL));
        cim.setShadowLayer(w * 0.006f, 0, w * 0.003f, 0x99000000);
        Paint cp = cim.getPaint();
        float cimMag = cp.getFontMetrics().descent - cp.getFontMetrics().ascent;
        cp.setShader(new LinearGradient(0, 0, 0, cimMag,
                new int[]{0xFFFBF9FD, 0xFFC9C0D6, 0xFFF1EDF6, 0xFFA99DBA},
                new float[]{0f, 0.45f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.setMargins(Math.round(w * CIM_BAL) - oldal, Math.round(w * CIM_FENT) - Math.round(cimMag * 0.18f), 0, 0);
        lista.addView(cim, clp);
        cim.measure(0, 0);
        int cimAlja = clp.topMargin + cim.getMeasuredHeight();

        // Csempék
        Typeface betu = getResources().getFont(R.font.csempe_betu);
        int csempeSzel = Math.round((w - 2 * oldal) * SKALA);
        float felirat = meretSzelesseghez("Számlafotó", betu, csempeSzel * FELIRAT_SZEL);
        for (int i = 0; i < CSEMPEK.length; i++) {
            Object[] c = CSEMPEK[i];
            FrameLayout csempe = new FrameLayout(this);
            ImageView kep = new ImageView(this);
            kep.setImageResource((Integer) c[0]);
            kep.setAdjustViewBounds(true);
            kep.setScaleType(ImageView.ScaleType.FIT_CENTER);
            csempe.addView(kep, new FrameLayout.LayoutParams(-1, -2));

            TextView t = new TextView(this);
            t.setText((String) c[1]);
            t.setTypeface(betu);
            t.setTextColor(0xFF1E0F33);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, felirat);
            t.setMaxLines(2);
            t.setLineSpacing(0, 0.95f);
            t.setIncludeFontPadding(false);
            FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.START);
            tlp.leftMargin = Math.round(csempeSzel * FELIRAT_BAL);
            csempe.addView(t, tlp);

            Class<?> hova = (Class<?>) c[2];
            csempe.setOnClickListener(v -> startActivity(new Intent(this, hova)));
            csempe.setOnTouchListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_DOWN) v.setAlpha(0.8f);
                else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) v.setAlpha(1f);
                return false;
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(csempeSzel, -2);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.topMargin = i == 0 ? Math.max(0, Math.round(w * CSEMPE_FENT) - cimAlja) : Math.round(w * CSEMPE_KOZ * SKALA);
            lista.addView(csempe, lp);
        }

        setContentView(gyoker);

        Felvetelek.kezdopont(this);
        if (!Tar.p(this).getBoolean("engedely_kerve2", false)) { // hangfájlok + híváslista (a hívó számához), egyszer
            Tar.p(this).edit().putBoolean("engedely_kerve2", true).apply();
            requestPermissions(new String[]{Felvetelek.engedelyNeve(), android.Manifest.permission.READ_CALL_LOG}, 1);
        }
        if (!Tar.p(this).getBoolean("engedely_kerve3", false)) { // hívókártya: hívás állapota (Kira 2026-12-15)
            Tar.p(this).edit().putBoolean("engedely_kerve3", true).apply();
            requestPermissions(new String[]{android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CALL_LOG}, 2);
        } else hivoKartyaEngedely();
        SzinkronJob.utemez(this);
    }

    /** A hívókártyához a „Megjelenítés más alkalmazások felett” engedély kell: egyszer elvisz a beállításhoz. */
    private void hivoKartyaEngedely() {
        if (android.provider.Settings.canDrawOverlays(this) || Tar.p(this).getBoolean("hivo_overlay_kerve", false)) return;
        Tar.p(this).edit().putBoolean("hivo_overlay_kerve", true).apply();
        new android.app.AlertDialog.Builder(this)
                .setMessage("A hívókártyához kapcsold be: Megjelenítés más alkalmazások felett.")
                .setPositiveButton("Beállítás", (d, x) -> startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("Később", null).show();
    }

    @Override
    public void onRequestPermissionsResult(int k, String[] e, int[] r) {
        SzinkronJob.most(this);
        if (k == 2) hivoKartyaEngedely();
    }

    /** Akkora betűméret (px), hogy a szöveg épp a megadott szélességű legyen. */
    private static float meretSzelesseghez(String s, Typeface tf, float szel) {
        Paint p = new Paint();
        p.setTypeface(tf);
        p.setTextSize(100f);
        return 100f * szel / p.measureText(s);
    }
}
