package hu.lanna.seged;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Egy jegyzet írása. Mentés gomb nincs: amit írsz, magától elmentődik (net nélkül is). */
public class SzerkesztoActivity extends Activity {
    private String lid;          // null = új jegyzet, még nincs mentve
    private String haz = "";
    private String mentettSzoveg = "", mentettHaz = "";
    private EditText iras;
    private TextView hazGomb;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable kesleltetett = this::ment;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getActionBar().setDisplayHomeAsUpEnabled(true);
        setTitle("");

        LinearLayout gyoker = new LinearLayout(this);
        gyoker.setOrientation(LinearLayout.VERTICAL);
        int p = Kinezet.dp(this, 16);

        hazGomb = new TextView(this);
        hazGomb.setTextSize(15);
        hazGomb.setTextColor(Kinezet.LILA);
        hazGomb.setPadding(p, Kinezet.dp(this, 12), p, Kinezet.dp(this, 12));
        hazGomb.setOnClickListener(v -> hazValaszto());
        gyoker.addView(hazGomb);
        View vonal = new View(this);
        vonal.setBackgroundColor(Kinezet.VONAL);
        gyoker.addView(vonal, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Kinezet.dp(this, 1)));

        ScrollView gorgeto = new ScrollView(this);
        gorgeto.setFillViewport(true);
        iras = new EditText(this);
        iras.setBackground(null);
        iras.setGravity(Gravity.TOP | Gravity.START);
        iras.setTextSize(17);
        iras.setTextColor(Kinezet.SOTET);
        iras.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        iras.setSingleLine(false);
        iras.setPadding(p, p, p, p);
        gorgeto.addView(iras, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        gyoker.addView(gorgeto, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(gyoker);

        Intent i = getIntent();
        String l = i.getStringExtra("lid");
        if (l != null && Tar.jegyzet(this, l) != null) {
            JSONObject j = Tar.jegyzet(this, l);
            lid = l;
            haz = j.optString("haz");
            mentettSzoveg = j.optString("szoveg");
            mentettHaz = haz;
            iras.setText(mentettSzoveg);
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            String targy = i.getStringExtra(Intent.EXTRA_SUBJECT);
            String sz = i.getStringExtra(Intent.EXTRA_TEXT);
            String egesz = ((targy != null && !targy.trim().isEmpty() ? targy.trim() + "\n" : "") + (sz == null ? "" : sz)).trim();
            iras.setText(egesz);
            ment();
        }
        if (lid == null) {
            iras.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        hazFelirat();

        iras.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void afterTextChanged(Editable s) {
                h.removeCallbacks(kesleltetett);
                h.postDelayed(kesleltetett, 1200);
            }
        });
    }

    private void hazFelirat() {
        hazGomb.setText(haz.isEmpty() ? "Ház" : haz);
    }

    private void ment() {
        String szoveg = iras.getText().toString();
        if (szoveg.equals(mentettSzoveg) && haz.equals(mentettHaz)) return;
        if (lid == null && szoveg.trim().isEmpty()) return;
        if (lid == null) lid = Tar.ujLid();
        Tar.helyiMentes(this, lid, szoveg, haz);
        mentettSzoveg = szoveg;
        mentettHaz = haz;
        SzinkronJob.most(this);
        JegyzetWidget.frissit(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(kesleltetett);
        ment();
    }

    private void hazValaszto() {
        List<String> minden = Tar.hazak(this);
        LinearLayout doboz = new LinearLayout(this);
        doboz.setOrientation(LinearLayout.VERTICAL);
        int p = Kinezet.dp(this, 16);
        doboz.setPadding(p, Kinezet.dp(this, 8), p, 0);
        EditText szuro = new EditText(this);
        szuro.setSingleLine(true);
        doboz.addView(szuro);
        ListView lista = new ListView(this);
        List<String> lathato = new ArrayList<>();
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, lathato);
        lista.setAdapter(ad);
        doboz.addView(lista, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Kinezet.dp(this, 380)));

        Runnable szur = () -> {
            String s = szuro.getText().toString().trim().toLowerCase(Locale.ROOT);
            lathato.clear();
            if (s.isEmpty()) lathato.add("Nincs ház");
            for (String x : minden) if (s.isEmpty() || x.toLowerCase(Locale.ROOT).contains(s)) lathato.add(x);
            ad.notifyDataSetChanged();
        };
        szur.run();
        szuro.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { szur.run(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Ház").setView(doboz).create();
        lista.setOnItemClickListener((pa, v, i, id) -> {
            String val = lathato.get(i);
            haz = "Nincs ház".equals(val) && szuro.getText().toString().trim().isEmpty() ? "" : val;
            hazFelirat();
            ment();
            d.dismiss();
        });
        d.show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Törlés");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        if (item.getItemId() == 1) {
            new AlertDialog.Builder(this).setMessage("Törlöd ezt a jegyzetet?")
                    .setPositiveButton("Törlés", (d, w) -> {
                        h.removeCallbacks(kesleltetett);
                        if (lid != null) {
                            Tar.torol(this, lid);
                            SzinkronJob.most(this);
                            JegyzetWidget.frissit(this);
                        }
                        lid = null;
                        mentettSzoveg = iras.getText().toString();
                        finish();
                    })
                    .setNegativeButton("Mégse", null).show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
