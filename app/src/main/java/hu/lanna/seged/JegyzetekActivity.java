package hu.lanna.seged;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A jegyzetek listája (ez nyílik az ikonra). */
public class JegyzetekActivity extends Activity {
    private final List<JSONObject> sorok = new ArrayList<>();
    private String keres = "";

    private int w;
    private LinearLayout racs;
    private android.widget.EditText kereso;
    private Typeface fejBetu;

    // Kira terve (960 széles minta) alapján, a képernyő szélességéhez mérve
    private static final float RACS_FENT = 0.31f, SOR_KOZ = 0.48f, CETLI = 0.5f;
    private static final float SZ_BAL = 0.17f, SZ_JOBB = 0.16f, SZ_FENT = 0.22f, SZ_LENT = 0.22f;
    private static final int[] CETLIK = {R.drawable.cetli_1, R.drawable.cetli_3, R.drawable.cetli_3, R.drawable.cetli_2};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0F0124);
        getWindow().setNavigationBarColor(Lap.HATTER_SZIN);
        w = getResources().getDisplayMetrics().widthPixels;
        fejBetu = getResources().getFont(R.font.csempe_betu);

        FrameLayout gyoker = new FrameLayout(this);
        gyoker.setBackground(new Lap.Hatter(this, R.drawable.jegyzetek_hatter, 480));

        android.widget.ScrollView gorgo = new android.widget.ScrollView(this);
        gorgo.setVerticalScrollBarEnabled(false);
        gorgo.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout belso = new LinearLayout(this);
        belso.setOrientation(LinearLayout.VERTICAL);
        belso.setPadding(0, Math.round(w * 0.03f), 0, Math.round(w * 0.3f));
        gorgo.setVerticalFadingEdgeEnabled(true);
        gorgo.setFadingEdgeLength(Math.round(w * 0.05f));

        kereso = new android.widget.EditText(this);
        kereso.setSingleLine(true);
        kereso.setTextColor(Lap.SOTET_SZOVEG);
        kereso.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.042f);
        kereso.setBackground(uveg(w * 0.03f));
        int kp = Math.round(w * 0.04f);
        kereso.setPadding(kp, 0, kp, 0);
        kereso.setVisibility(View.GONE);
        kereso.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a2, int c, int d) { }
            @Override public void onTextChanged(CharSequence x, int a2, int c, int d) { keres = x.toString().trim(); mutat(); }
            @Override public void afterTextChanged(android.text.Editable e) { }
        });
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-1, Math.round(w * 0.12f));
        klp.setMargins(Math.round(w * 0.06f), 0, Math.round(w * 0.06f), Math.round(w * 0.03f));
        belso.addView(kereso, klp);

        racs = new LinearLayout(this);
        racs.setOrientation(LinearLayout.VERTICAL);
        belso.addView(racs, new LinearLayout.LayoutParams(-1, -2));
        gorgo.addView(belso, new android.widget.ScrollView.LayoutParams(-1, -2));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(-1, -1);
        glp.topMargin = Math.round(w * (RACS_FENT - 0.03f));
        gyoker.addView(gorgo, glp);

        // Vissza a főoldalra: a "Jegyzetek" feliratra bökve (Kira: nincs vissza nyíl)
        View cim = new View(this);
        cim.setOnClickListener(v -> vissza());
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(Math.round(w * 0.55f), Math.round(w * 0.2f), Gravity.TOP | Gravity.START);
        nlp.leftMargin = Math.round(w * 0.06f);
        nlp.topMargin = Math.round(w * 0.07f);
        gyoker.addView(cim, nlp);

        // Új jegyzet: a ceruzára bökve (a háttérkép része, 960 széles mintán x 590–910, y 70–280)
        View ceruza = new View(this);
        ceruza.setOnClickListener(v -> startActivity(new Intent(this, SzerkesztoActivity.class)));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Math.round(w * 0.34f), Math.round(w * 0.22f), Gravity.TOP | Gravity.END);
        clp.rightMargin = Math.round(w * 0.05f);
        clp.topMargin = Math.round(w * 0.07f);
        gyoker.addView(ceruza, clp);

        // Alsó sor: kereső és névsor kör
        LinearLayout also = new LinearLayout(this);
        also.setGravity(Gravity.CENTER);
        int gm = Math.round(w * 0.13f);
        also.addView(korGomb(R.drawable.ikon_kereses, v -> keresoValt()), new LinearLayout.LayoutParams(gm, gm));
        LinearLayout.LayoutParams nvlp = new LinearLayout.LayoutParams(gm, gm);
        nvlp.leftMargin = Math.round(w * 0.06f);
        also.addView(korGomb(R.drawable.ikon_szemely, v -> startActivity(new Intent(this, NevsorActivity.class))), nvlp);
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        alp.bottomMargin = Math.round(w * 0.08f);
        gyoker.addView(also, alp);

        setContentView(gyoker);

        Felvetelek.kezdopont(this);
        if (!Tar.p(this).getBoolean("engedely_kerve2", false)) { // hangfájlok + híváslista (a hívó számához), egyszer
            Tar.p(this).edit().putBoolean("engedely_kerve2", true).apply();
            requestPermissions(new String[]{Felvetelek.engedelyNeve(), android.Manifest.permission.READ_CALL_LOG}, 1);
        }
        SzinkronJob.utemez(this);
    }

    private void vissza() {
        if (isTaskRoot()) startActivity(new Intent(this, FooldalActivity.class));
        finish();
    }

    @Override
    public void onBackPressed() { vissza(); }

    @Override
    protected void onResume() {
        super.onResume();
        frissit();
    }

    private void frissit() {
        mutat();
        if (Api.kulcs(this).isEmpty()) { kodKer(); return; }
        new Thread(() -> {
            boolean kodKell = false;
            try { Szinkron.futtat(this); } catch (Api.KodKell e) { kodKell = true; } catch (Exception ignored) { }
            final boolean kk = kodKell;
            runOnUiThread(() -> { mutat(); if (kk) kodKer(); });
        }).start();
    }

    private android.app.AlertDialog kodAblak;

    /** Egyszer kéri a kódot (vagy újra, ha a szerver nem fogadta el). */
    private void kodKer() {
        if (isFinishing() || (kodAblak != null && kodAblak.isShowing())) return;
        android.widget.EditText be = new android.widget.EditText(this);
        be.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        int p = Kinezet.dp(this, 20);
        FrameLayout keret = new FrameLayout(this);
        keret.setPadding(p, Kinezet.dp(this, 8), p, 0);
        keret.addView(be);
        kodAblak = new android.app.AlertDialog.Builder(this)
                .setTitle("Kód")
                .setView(keret)
                .setCancelable(false)
                .setPositiveButton("OK", (d, w) -> {
                    String k = be.getText().toString().trim();
                    if (!k.isEmpty()) Tar.p(this).edit().putString("kulcs", k).apply();
                    frissit();
                })
                .create();
        kodAblak.show();
    }

    @Override
    public void onRequestPermissionsResult(int k, String[] e, int[] r) {
        SzinkronJob.most(this);
    }

    private void mutat() {
        sorok.clear();
        String szo = keres.toLowerCase(Locale.ROOT);
        for (JSONObject j : Tar.lathatok(this)) {
            if (!szo.isEmpty() && !(j.optString("szoveg") + "\n" + j.optString("haz")).toLowerCase(Locale.ROOT).contains(szo)) continue;
            sorok.add(j);
        }
        rajzol();
    }

    /** Világos, üveges lila gomb/mező (mint a mintán az "Új jegyzet"). */
    private android.graphics.drawable.GradientDrawable uveg(float sugar) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFD3C4E3, 0xFFB7A2CE, 0xFF9C86B6});
        g.setCornerRadius(sugar);
        g.setStroke(Math.max(2, Math.round(w * 0.003f)), 0xFFE6DCF1);
        return g;
    }

    private View korGomb(int ikon, View.OnClickListener katt) {
        android.widget.ImageView i = new android.widget.ImageView(this);
        i.setImageResource(ikon);
        int p = Math.round(w * 0.032f);
        i.setPadding(p, p, p, p);
        android.graphics.drawable.GradientDrawable g = uveg(0);
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        i.setBackground(g);
        i.setElevation(w * 0.01f);
        i.setOnClickListener(katt);
        return i;
    }

    private void keresoValt() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (kereso.getVisibility() == View.VISIBLE) {
            kereso.setText("");
            kereso.setVisibility(View.GONE);
            imm.hideSoftInputFromWindow(kereso.getWindowToken(), 0);
        } else {
            kereso.setVisibility(View.VISIBLE);
            kereso.requestFocus();
            imm.showSoftInput(kereso, 0);
        }
    }

    /** A jegyzetek cetlikként, két oszlopban. */
    private void rajzol() {
        racs.removeAllViews();
        LinearLayout sor = null;
        for (int i = 0; i < sorok.size(); i++) {
            if (i % 2 == 0) {
                sor = new LinearLayout(this);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, Math.round(w * CETLI));
                if (i > 0) slp.topMargin = Math.round(w * (SOR_KOZ - CETLI));
                racs.addView(sor, slp);
            }
            sor.addView(cetli(sorok.get(i), i), new LinearLayout.LayoutParams(0, -1, 1));
        }
        // páratlan számú jegyzetnél az utolsó cetli is csak fél szélességű (üres hely mellette)
        if (sor != null && sorok.size() % 2 == 1) sor.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1));
    }

    private View cetli(JSONObject j, int i) {
        FrameLayout c = new FrameLayout(this);
        c.setBackgroundResource(CETLIK[i % 4]);
        int cs = Math.round(w * CETLI);
        LinearLayout sz = new LinearLayout(this);
        sz.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        lp.setMargins(Math.round(cs * SZ_BAL), Math.round(cs * SZ_FENT), Math.round(cs * SZ_JOBB), Math.round(cs * SZ_LENT));
        c.addView(sz, lp);

        // A cetlin: a jegyzet címe, alatta a ház címkében
        String haz = j.optString("haz");
        String fej = Tar.cim(j.optString("szoveg"));
        TextView f = new TextView(this);
        f.setText(fej.isEmpty() ? "…" : fej);
        f.setTypeface(fejBetu);
        f.setTextColor(Lap.SOTET_SZOVEG);
        f.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.037f);
        f.setLineSpacing(0, 1.08f);
        f.setMaxLines(4);
        f.setEllipsize(android.text.TextUtils.TruncateAt.END);
        org.json.JSONArray fotok = j.optJSONArray("fotok");
        int fdb = fotok == null ? 0 : fotok.length();
        if (fej.isEmpty() && fdb > 0) {
            // nincs szöveg: a fotó van a cetlin
            android.widget.ImageView k = new android.widget.ImageView(this);
            k.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            k.setClipToOutline(true);
            android.graphics.drawable.GradientDrawable kg = new android.graphics.drawable.GradientDrawable();
            kg.setCornerRadius(w * 0.015f);
            kg.setColor(0x22000000);
            k.setBackground(kg);
            android.graphics.Bitmap bm = Fotok.kicsi(this, fotok.optString(0), Math.round(cs * 0.6f));
            if (bm != null) k.setImageBitmap(bm);
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-1, 0, 1);
            klp.bottomMargin = Math.round(w * 0.01f);
            sz.addView(k, klp);
        } else {
            sz.addView(f, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        if (fdb > 0) { // gemkapocs + darabszám a cetli jobb alsó sarkában
            LinearLayout kapocs = new LinearLayout(this);
            kapocs.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.ImageView ki = new android.widget.ImageView(this);
            ki.setImageResource(R.drawable.ikon_gemkapocs);
            int kd = Math.round(w * 0.045f);
            kapocs.addView(ki, new LinearLayout.LayoutParams(kd, kd));
            TextView db = new TextView(this);
            db.setText(String.valueOf(fdb));
            db.setTextColor(0xFF3A2752);
            db.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.03f);
            kapocs.addView(db);
            FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
            kp.setMargins(0, 0, Math.round(cs * SZ_JOBB), Math.round(cs * SZ_LENT * 0.55f));
            c.addView(kapocs, kp);
        }
        if (!haz.isEmpty()) {
            TextView c2 = new TextView(this);
            c2.setText(haz);
            c2.setTextColor(0xFF3A2752);
            c2.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.03f);
            c2.setSingleLine(true);
            c2.setEllipsize(android.text.TextUtils.TruncateAt.END);
            int hp = Math.round(w * 0.022f), vp = Math.round(w * 0.008f);
            c2.setPadding(hp, vp, hp, vp);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(w * 0.03f);
            g.setStroke(Math.max(2, Math.round(w * 0.0022f)), 0xFF9F8BBE);
            g.setColor(0x14FFFFFF);
            c2.setBackground(g);
            sz.addView(c2, new LinearLayout.LayoutParams(-2, -2));
        }
        if (j.optBoolean("piszkos")) { // még nincs fent a szerveren
            View pont = new View(this);
            pont.setBackground(Kinezet.kor(Kinezet.SARGA));
            int d = Math.round(w * 0.02f);
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(d, d, Gravity.TOP | Gravity.END);
            plp.setMargins(0, Math.round(cs * 0.2f), Math.round(cs * 0.17f), 0);
            c.addView(pont, plp);
        }
        String lid = j.optString("lid");
        c.setOnClickListener(v -> {
            Intent n = new Intent(this, SzerkesztoActivity.class);
            n.putExtra("lid", lid);
            startActivity(n);
        });
        return c;
    }
}
