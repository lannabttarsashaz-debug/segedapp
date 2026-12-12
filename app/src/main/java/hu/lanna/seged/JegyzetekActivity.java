package hu.lanna.seged;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A jegyzetek listája (ez nyílik az ikonra). */
public class JegyzetekActivity extends Activity {
    private final List<JSONObject> sorok = new ArrayList<>();
    private String keres = "";
    private Adapter adapter;

    private Lap lap;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lap = new Lap(this, this::finish);
        int w = lap.w;

        VonalasLista lista = new VonalasLista(this, Math.round(w * 0.105f));
        lista.setDivider(new android.graphics.drawable.ColorDrawable(Lap.VONAL_SZIN));
        lista.setDividerHeight(Math.max(2, Math.round(w * 0.002f)));
        lista.setSelector(new android.graphics.drawable.ColorDrawable(0x22B9A6D6));
        lista.setVerticalScrollBarEnabled(false);
        lista.setOverScrollMode(View.OVER_SCROLL_NEVER);
        adapter = new Adapter();
        lista.setAdapter(adapter);
        lista.setOnItemClickListener((p, v, i, id) -> {
            Intent n = new Intent(this, SzerkesztoActivity.class);
            n.putExtra("lid", sorok.get(i).optString("lid"));
            startActivity(n);
        });
        lap.tartalom.addView(lista, new FrameLayout.LayoutParams(-1, -1));

        android.widget.EditText kereso = new android.widget.EditText(this);
        kereso.setBackground(null);
        kereso.setSingleLine(true);
        kereso.setTextColor(Lap.SOTET_SZOVEG);
        kereso.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.04f);
        android.graphics.drawable.Drawable nagyito = getDrawable(R.drawable.ikon_kereses);
        int nm = Math.round(w * 0.05f);
        nagyito.setBounds(0, 0, nm, nm);
        kereso.setCompoundDrawables(nagyito, null, null, null);
        kereso.setCompoundDrawablePadding(Math.round(w * 0.02f));
        kereso.setPadding(Math.round(w * 0.015f), 0, 0, 0);
        kereso.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence x, int a, int c, int d) { keres = x.toString().trim(); mutat(); }
            @Override public void afterTextChanged(android.text.Editable e) { }
        });
        lap.sav.addView(kereso, new LinearLayout.LayoutParams(0, lap.gombMag(), 1));

        TextView nevsor = lap.kontur(this, "Névsor", false);
        nevsor.setOnClickListener(v -> startActivity(new Intent(this, NevsorActivity.class)));
        lap.sav.addView(nevsor, lap.gombHely(true));

        TextView uj = lap.sotet(this, "Új jegyzet");
        uj.setOnClickListener(v -> startActivity(new Intent(this, SzerkesztoActivity.class)));
        lap.sav.addView(uj, lap.gombHely(true));

        setContentView(lap.gyoker);

        Felvetelek.kezdopont(this);
        if (!Tar.p(this).getBoolean("engedely_kerve2", false)) { // hangfájlok + híváslista (a hívó számához), egyszer
            Tar.p(this).edit().putBoolean("engedely_kerve2", true).apply();
            requestPermissions(new String[]{Felvetelek.engedelyNeve(), android.Manifest.permission.READ_CALL_LOG}, 1);
        }
        SzinkronJob.utemez(this);
    }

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
        adapter.notifyDataSetChanged();
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return sorok.size(); }
        @Override public Object getItem(int i) { return sorok.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View regi, ViewGroup szulo) {
            JSONObject j = sorok.get(i);
            int w = lap.w;
            LinearLayout sor = new LinearLayout(JegyzetekActivity.this);
            sor.setOrientation(LinearLayout.HORIZONTAL);
            sor.setGravity(Gravity.CENTER_VERTICAL);
            int fp = Math.round(w * 0.03f);
            sor.setPadding(0, fp, Math.round(w * 0.01f), fp);
            sor.setMinimumHeight(Math.round(w * 0.105f));

            LinearLayout szoveg = new LinearLayout(JegyzetekActivity.this);
            szoveg.setOrientation(LinearLayout.VERTICAL);
            String haz = j.optString("haz");
            if (!haz.isEmpty()) {
                TextView hz = new TextView(JegyzetekActivity.this);
                hz.setText(haz);
                hz.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.044f);
                hz.setTextColor(Lap.SOTET_SZOVEG);
                hz.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
                hz.setSingleLine(true);
                hz.setEllipsize(android.text.TextUtils.TruncateAt.END);
                szoveg.addView(hz);
            }
            TextView cim = new TextView(JegyzetekActivity.this);
            String c = Tar.cim(j.optString("szoveg"));
            cim.setText(c.isEmpty() ? "…" : c);
            cim.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.038f);
            cim.setTextColor(0xFF2B2238);
            cim.setMaxLines(2);
            cim.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (!haz.isEmpty()) cim.setPadding(0, Math.round(w * 0.006f), 0, 0);
            szoveg.addView(cim);
            sor.addView(szoveg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            if (j.optBoolean("piszkos")) { // még nincs fent a szerveren
                View pont = new View(JegyzetekActivity.this);
                pont.setBackground(Kinezet.kor(Kinezet.SARGA));
                int d = Math.round(w * 0.022f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d, d);
                lp.setMargins(Kinezet.dp(JegyzetekActivity.this, 10), 0, 0, 0);
                sor.addView(pont, lp);
            }
            return sor;
        }
    }

    /** Lista, ami az utolsó jegyzet alatt üres vonalakkal tölti ki a lapot (mint egy vonalas füzet). */
    private static final class VonalasLista extends ListView {
        private final int koz;
        private final android.graphics.Paint p = new android.graphics.Paint();

        VonalasLista(android.content.Context c, int koz) {
            super(c);
            this.koz = koz;
            p.setColor(Lap.VONAL_SZIN);
            setWillNotDraw(false);
        }

        @Override
        protected void dispatchDraw(android.graphics.Canvas c) {
            super.dispatchDraw(c);
            int n = getChildCount();
            int y;
            if (n == 0) y = 0;
            else if (getLastVisiblePosition() >= getCount() - 1) y = getChildAt(n - 1).getBottom();
            else return;
            float vast = Math.max(2, getDividerHeight());
            for (y = y + (n == 0 ? koz : 0); y < getHeight(); y += koz) c.drawRect(0, y, getWidth(), y + vast, p);
        }
    }
}
