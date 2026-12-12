package hu.lanna.seged;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SearchView;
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

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Jegyzetek");
        FrameLayout gyoker = new FrameLayout(this);
        ListView lista = new ListView(this);
        lista.setDivider(new android.graphics.drawable.ColorDrawable(Kinezet.VONAL));
        lista.setDividerHeight(Kinezet.dp(this, 1));
        lista.setClipToPadding(false);
        lista.setPadding(0, 0, 0, Kinezet.dp(this, 96));
        adapter = new Adapter();
        lista.setAdapter(adapter);
        lista.setOnItemClickListener((p, v, i, id) -> {
            Intent n = new Intent(this, SzerkesztoActivity.class);
            n.putExtra("lid", sorok.get(i).optString("lid"));
            startActivity(n);
        });
        gyoker.addView(lista);

        TextView uj = new TextView(this);
        uj.setText("+");
        uj.setTextSize(30);
        uj.setTextColor(0xFFFFFFFF);
        uj.setGravity(Gravity.CENTER);
        uj.setBackground(Kinezet.kor(Kinezet.LILA));
        uj.setElevation(Kinezet.dp(this, 6));
        int m = Kinezet.dp(this, 60);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(m, m, Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, Kinezet.dp(this, 22), Kinezet.dp(this, 28));
        gyoker.addView(uj, lp);
        uj.setOnClickListener(v -> startActivity(new Intent(this, SzerkesztoActivity.class)));
        setContentView(gyoker);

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

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuItem k = menu.add("Keresés");
        k.setIcon(android.R.drawable.ic_menu_search);
        k.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS | MenuItem.SHOW_AS_ACTION_COLLAPSE_ACTION_VIEW);
        SearchView sv = new SearchView(this);
        sv.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String q) { return true; }
            @Override public boolean onQueryTextChange(String q) { keres = q == null ? "" : q.trim(); mutat(); return true; }
        });
        k.setActionView(sv);
        MenuItem sz = menu.add("Számla");
        sz.setIcon(android.R.drawable.ic_menu_camera);
        sz.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        sz.setOnMenuItemClickListener(m -> { startActivity(new Intent(this, SzamlaActivity.class)); return true; });
        menu.add("Névsor").setOnMenuItemClickListener(m -> { startActivity(new Intent(this, NevsorActivity.class)); return true; });
        return true;
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return sorok.size(); }
        @Override public Object getItem(int i) { return sorok.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View regi, ViewGroup szulo) {
            JSONObject j = sorok.get(i);
            LinearLayout sor = new LinearLayout(JegyzetekActivity.this);
            sor.setOrientation(LinearLayout.HORIZONTAL);
            sor.setGravity(Gravity.CENTER_VERTICAL);
            int p = Kinezet.dp(JegyzetekActivity.this, 16);
            sor.setPadding(p, Kinezet.dp(JegyzetekActivity.this, 12), p, Kinezet.dp(JegyzetekActivity.this, 12));

            LinearLayout szoveg = new LinearLayout(JegyzetekActivity.this);
            szoveg.setOrientation(LinearLayout.VERTICAL);
            TextView cim = new TextView(JegyzetekActivity.this);
            String c = Tar.cim(j.optString("szoveg"));
            cim.setText(c.isEmpty() ? "…" : c);
            cim.setTextSize(17);
            cim.setTextColor(Kinezet.SOTET);
            cim.setTypeface(Typeface.DEFAULT_BOLD);
            cim.setSingleLine(true);
            cim.setEllipsize(android.text.TextUtils.TruncateAt.END);
            szoveg.addView(cim);
            TextView al = new TextView(JegyzetekActivity.this);
            String haz = j.optString("haz");
            al.setText((haz.isEmpty() ? "" : haz + "  ·  ") + Kinezet.datum(j.optString("modositva")));
            al.setTextSize(13);
            al.setTextColor(Kinezet.SZURKE);
            al.setSingleLine(true);
            szoveg.addView(al);
            sor.addView(szoveg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            if (j.optBoolean("piszkos")) { // még nincs fent a szerveren
                View pont = new View(JegyzetekActivity.this);
                pont.setBackground(Kinezet.kor(Kinezet.SARGA));
                int d = Kinezet.dp(JegyzetekActivity.this, 10);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d, d);
                lp.setMargins(Kinezet.dp(JegyzetekActivity.this, 10), 0, 0, 0);
                sor.addView(pont, lp);
            }
            return sor;
        }
    }
}
