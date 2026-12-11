package hu.lanna.seged;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hívók névsora: az órán felvett hívásokból (Muse-leirat + a híváslistából a szám).
 * Koppintás: név és ház javítása, hívás. A hiányos sorok elöl, narancs ponttal.
 */
public class NevsorActivity extends Activity {
    private final List<JSONObject> sorok = new ArrayList<>();
    private String keres = "";
    private Adapter adapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Névsor");
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        ListView lista = new ListView(this);
        lista.setDivider(new android.graphics.drawable.ColorDrawable(Kinezet.VONAL));
        lista.setDividerHeight(Kinezet.dp(this, 1));
        adapter = new Adapter();
        lista.setAdapter(adapter);
        lista.setOnItemClickListener((p, v, i, id) -> szerkeszt(sorok.get(i)));
        setContentView(lista);
    }

    @Override
    protected void onResume() {
        super.onResume();
        mutat();
        new Thread(() -> {
            try { Szinkron.futtat(this); } catch (Exception ignored) { }
            runOnUiThread(this::mutat);
        }).start();
    }

    static boolean hianyos(JSONObject x) {
        return x.optString("nev").trim().isEmpty() || x.optString("haz").trim().isEmpty();
    }

    private void mutat() {
        sorok.clear();
        String szo = keres.toLowerCase(Locale.ROOT);
        JSONArray a = Tar.nevsor(this);
        List<JSONObject> hiany = new ArrayList<>(), tobbi = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            String ossz = (x.optString("nev") + "\n" + x.optString("haz") + "\n" + x.optString("szam")).toLowerCase(Locale.ROOT);
            if (!szo.isEmpty() && !ossz.contains(szo)) continue;
            (hianyos(x) ? hiany : tobbi).add(x);
        }
        java.util.Comparator<JSONObject> ujElol = (x, y) -> y.optString("datum").compareTo(x.optString("datum"));
        hiany.sort(ujElol);
        tobbi.sort((x, y) -> x.optString("nev").compareToIgnoreCase(y.optString("nev")));
        sorok.addAll(hiany);
        sorok.addAll(tobbi);
        adapter.notifyDataSetChanged();
    }

    private void szerkeszt(JSONObject x) {
        String id = x.optString("id"), szam = x.optString("szam");
        final String[] haz = {x.optString("haz")};
        LinearLayout doboz = new LinearLayout(this);
        doboz.setOrientation(LinearLayout.VERTICAL);
        int p = Kinezet.dp(this, 20);
        doboz.setPadding(p, Kinezet.dp(this, 8), p, 0);
        EditText nev = new EditText(this);
        nev.setSingleLine(true);
        nev.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nev.setText(x.optString("nev"));
        doboz.addView(nev);
        Button hazGomb = new Button(this);
        hazGomb.setAllCaps(false);
        hazGomb.setText(haz[0].isEmpty() ? "Ház" : haz[0]);
        hazGomb.setOnClickListener(v -> HazValaszto.mutat(this, h -> { haz[0] = h; hazGomb.setText(h.isEmpty() ? "Ház" : h); }));
        doboz.addView(hazGomb);
        new AlertDialog.Builder(this).setTitle(szam).setView(doboz)
                .setPositiveButton("Mentés", (d, w) -> {
                    Tar.nevsorJavit(this, id, nev.getText().toString().trim(), haz[0]);
                    mutat();
                    SzinkronJob.most(this);
                })
                .setNeutralButton("Hívás", (d, w) -> startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + szam))))
                .setNegativeButton("Mégse", null)
                .show();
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
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return sorok.size(); }
        @Override public Object getItem(int i) { return sorok.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View regi, ViewGroup szulo) {
            JSONObject x = sorok.get(i);
            LinearLayout sor = new LinearLayout(NevsorActivity.this);
            sor.setGravity(Gravity.CENTER_VERTICAL);
            int p = Kinezet.dp(NevsorActivity.this, 16);
            sor.setPadding(p, Kinezet.dp(NevsorActivity.this, 12), p, Kinezet.dp(NevsorActivity.this, 12));
            LinearLayout sz = new LinearLayout(NevsorActivity.this);
            sz.setOrientation(LinearLayout.VERTICAL);
            TextView cim = new TextView(NevsorActivity.this);
            String n = x.optString("nev");
            cim.setText(n.isEmpty() ? x.optString("szam") : n);
            cim.setTextSize(17);
            cim.setTextColor(Kinezet.SOTET);
            cim.setTypeface(Typeface.DEFAULT_BOLD);
            cim.setSingleLine(true);
            cim.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sz.addView(cim);
            TextView al = new TextView(NevsorActivity.this);
            String haz = x.optString("haz");
            al.setText((haz.isEmpty() ? "" : haz + "  ·  ") + (n.isEmpty() ? "" : x.optString("szam")));
            al.setTextSize(13);
            al.setTextColor(Kinezet.SZURKE);
            al.setSingleLine(true);
            al.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sz.addView(al);
            sor.addView(sz, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (hianyos(x)) {
                View pont = new View(NevsorActivity.this);
                pont.setBackground(Kinezet.kor(0xFFF08C2E));
                int d = Kinezet.dp(NevsorActivity.this, 10);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d, d);
                lp.setMargins(Kinezet.dp(NevsorActivity.this, 10), 0, 0, 0);
                sor.addView(pont, lp);
            }
            return sor;
        }
    }
}
