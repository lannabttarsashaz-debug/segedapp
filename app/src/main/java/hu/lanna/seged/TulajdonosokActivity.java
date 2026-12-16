package hu.lanna.seged;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;

/**
 * Tulajdonosi adatok (Kira terve, 4 képernyő): főoldal a házakkal és keresővel, keresési találatok,
 * egy ház tulajdonosai (lépcsőház, emelet, ajtó, név), tulajdonosi kártya. Csak olvas; hívás/levél a telefon
 * saját tárcsázójával/levelezőjével. Vissza: a "Tulajdonosi adatok" feliratra bökve (vagy a telefon Vissza gombjával).
 */
public class TulajdonosokActivity extends Activity {

    private static final int SOTET = 0xFF261638, SZURKE = 0xFF6E6080, KONTUR = 0xFF9F8BBE, VONAL = 0xFFCDBFDC;

    // Papírkép (971×1619) pontjai
    private static final float P_SZEL = 971f, P_TEST = 911f, P_TEST_BAL = 29f, P_TEST_FENT = 33f;
    private static final int P_SZ_FENT = 200, P_SZ_LENT = 1400;
    private static final float T_BAL = 59, T_JOBB = 61, T_FENT = 90, T_LENT = 112;

    private int w;
    private Typeface serif, kozepes, szuk;
    private JSONArray hazak = new JSONArray();

    // Állapot: 0 = főoldal (házak / keresés), 1 = ház, 2 = kártya, 3 = levélírás, 4 = tulajdonosi megjegyzés
    private int szint = 0;
    /** Egyenlegközlő a kártya alján (a Könyvelés Befizetések számolásából). */
    private Map<String, Object[]> egyenlegek = new HashMap<>();
    private int levelHonnan = 0;
    private String levelCim = "", levelNev = "", levelLid = "";
    private LinearLayout urlap;
    private EditText targy, szoveg;
    private TextView kuldGomb;
    private final List<View> urlapFelso = new ArrayList<>(); // írás közben (nyitott billentyűzetnél) elrejtve
    private boolean billNyitva = false;
    private int hazIdx = -1;
    private JSONObject kartyaAlb;
    private String kartyaHaz = "";
    private int kartyaHonnan = 0;

    private EditText kereso;
    private LinearLayout fej;
    private ListView lista;
    private final List<Object[]> sorok = new ArrayList<>(); // {tipus, ...}
    private Adapter adapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF1A0C24);
        getWindow().setNavigationBarColor(0xFF1D1027);
        w = getResources().getDisplayMetrics().widthPixels;
        serif = getResources().getFont(R.font.csempe_betu);
        kozepes = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        szuk = Typeface.create("sans-serif-condensed", Typeface.NORMAL);

        FrameLayout gyoker = new FrameLayout(this);
        gyoker.setBackground(new Lap.Hatter(this, R.drawable.tul_hatter, 360));

        View cim = new View(this);
        cim.setOnClickListener(v -> vissza());
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Math.round(w * 0.62f), Math.round(w * 0.24f), Gravity.TOP | Gravity.START);
        clp.leftMargin = Math.round(w * 0.06f);
        clp.topMargin = Math.round(w * 0.1f);
        gyoker.addView(cim, clp);

        // Papír: a lap teste a képernyő 92%-a, a "Tulajdonosi adatok" felirat alatt
        float pw = w * 0.92f * P_SZEL / P_TEST;
        float s = pw / P_SZEL;
        FrameLayout papir = new FrameLayout(this);
        papir.setBackground(new Szeletes(this, R.drawable.tul_papir, P_SZ_FENT, P_SZ_LENT));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(Math.round(pw), -1, Gravity.CENTER_HORIZONTAL);
        plp.topMargin = Math.round(w * 0.338f - P_TEST_FENT * s);
        plp.bottomMargin = Math.round(w * 0.025f);
        gyoker.addView(papir, plp);

        LinearLayout tart = new LinearLayout(this);
        tart.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -1);
        tlp.setMargins(Math.round(T_BAL * s), Math.round(T_FENT * s), Math.round(T_JOBB * s), Math.round(T_LENT * s));
        papir.addView(tart, tlp);

        kereso = new EditText(this);
        kereso.setSingleLine(true);
        kereso.setTextColor(SOTET);
        kereso.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.036f);
        GradientDrawable kg = new GradientDrawable();
        kg.setCornerRadius(w * 0.04f);
        kg.setStroke(Math.max(2, Math.round(w * 0.0028f)), KONTUR);
        kg.setColor(0x26FFFFFF);
        kereso.setBackground(kg);
        android.graphics.drawable.Drawable nagyito = getDrawable(R.drawable.ikon_kereses);
        int nm = Math.round(w * 0.045f);
        nagyito.setBounds(0, 0, nm, nm);
        kereso.setCompoundDrawables(nagyito, null, null, null);
        kereso.setCompoundDrawablePadding(Math.round(w * 0.025f));
        kereso.setPadding(Math.round(w * 0.03f), 0, Math.round(w * 0.03f), 0);
        kereso.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence x, int a, int c, int d) { if (szint == 0) mutat(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-1, Math.round(w * 0.08f));
        klp.bottomMargin = Math.round(w * 0.02f);
        tart.addView(kereso, klp);

        fej = new LinearLayout(this);
        fej.setOrientation(LinearLayout.VERTICAL);
        tart.addView(fej, new LinearLayout.LayoutParams(-1, -2));

        lista = new ListView(this);
        lista.setDivider(new ColorDrawable(VONAL));
        lista.setDividerHeight(Math.max(2, Math.round(w * 0.002f)));
        lista.setSelector(new ColorDrawable(0x22B9A6D6));
        lista.setVerticalScrollBarEnabled(false);
        lista.setOverScrollMode(View.OVER_SCROLL_NEVER);
        adapter = new Adapter();
        lista.setAdapter(adapter);
        lista.setOnItemClickListener((p, v, i, id) -> katt(i));
        tart.addView(lista, new LinearLayout.LayoutParams(-1, 0, 1));
        urlapEpit(tart);
        megjEpit(tart);

        setContentView(gyoker);
        // Nyitott billentyűzetnél a szövegírás kapja a papír teljes magasságát.
        gyoker.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            android.graphics.Rect r = new android.graphics.Rect();
            gyoker.getWindowVisibleDisplayFrame(r);
            int teljes = gyoker.getRootView().getHeight();
            boolean ny = teljes - r.bottom > teljes * 0.15f;
            if (ny != billNyitva) { billNyitva = ny; irasNezet(); }
        });

        hazak = Tulajdonosok.hazak(this);
        egyenlegek = Egyenlegek.betolt(this);
        mutat();
        nyitKartya(getIntent().getStringExtra("haz"), getIntent().getStringExtra("alb"));
        new Thread(() -> {
            try {
                if (Tulajdonosok.frissit(this)) runOnUiThread(() -> { hazak = Tulajdonosok.hazak(this); mutat(); });
            } catch (Exception ignored) { }
            try {
                if (Egyenlegek.frissit(this)) runOnUiThread(() -> { egyenlegek = Egyenlegek.betolt(this); mutat(); });
            } catch (Exception ignored) { }
            try {
                if (TulMegj.frissit(this)) runOnUiThread(() -> { if (szint != 4) mutat(); else if (megjSzerkId == null) megjRajz(); });
            } catch (Exception ignored) { }
        }).start();
    }

    @Override
    public void onBackPressed() { vissza(); }

    private void vissza() {
        if (szint == 4) { megjBezar(); return; }
        if (szint == 3) {
            if (targy.length() + szoveg.length() == 0) { levelBezar(); return; }
            new AlertDialog.Builder(this).setMessage("Elveted a levelet?")
                    .setPositiveButton("Elvetem", (d, i) -> levelBezar())
                    .setNegativeButton("Mégse", null).show();
        } else if (szint == 2) { szint = kartyaHonnan; mutat(); }
        else if (szint == 1 && hazbolNyitva) finish();
        else if (szint == 1) { szint = 0; mutat(); }
        else finish();
    }

    // ---------- tartalom ----------

    private void mutat() {
        sorok.clear();
        fej.removeAllViews();
        fej.setVisibility(View.VISIBLE);
        kereso.setVisibility(szint == 0 ? View.VISIBLE : View.GONE);
        lista.setVisibility(szint >= 3 ? View.GONE : View.VISIBLE);
        urlap.setVisibility(szint == 3 ? View.VISIBLE : View.GONE);
        megjLap.setVisibility(szint == 4 ? View.VISIBLE : View.GONE);
        if (szint == 4) {
            fejlec(kartyaNev(), "Megjegyzések");
            adapter.notifyDataSetChanged();
            return;
        }
        if (szint == 3) {
            fejlec(levelNev.isEmpty() ? levelCim : levelNev, "Címzett: " + levelCim);
            adapter.notifyDataSetChanged();
            return;
        }
        if (szint == 0) {
            String q = kereso.getText().toString().trim();
            if (q.isEmpty()) {
                for (int i = 0; i < hazak.length(); i++) sorok.add(new Object[]{"haz", i});
            } else {
                String nq = norm(q), sz = q.replaceAll("\\D", "");
                for (int i = 0; i < hazak.length(); i++) {
                    JSONObject h = hazak.optJSONObject(i);
                    JSONArray al = h.optJSONArray("alb");
                    boolean hazIllik = norm(h.optString("nev")).contains(nq);
                    for (int k = 0; al != null && k < al.length(); k++) {
                        JSONObject a = al.optJSONObject(k);
                        if (hazIllik || illik(a, nq, sz)) sorok.add(new Object[]{"talalat", i, a});
                    }
                }
            }
        } else if (szint == 1) {
            JSONObject h = hazak.optJSONObject(hazIdx);
            fejlec(h.optString("nev"), null);
            JSONArray al = h.optJSONArray("alb");
            String lep = null, emelet = null;
            for (int k = 0; al != null && k < al.length(); k++) {
                JSONObject a = al.optJSONObject(k);
                String l = a.optString("lep");
                if (!l.equals(lep)) {
                    lep = l;
                    emelet = null;
                    if (!l.isEmpty()) sorok.add(new Object[]{"lepcso", l + " lépcsőház"});
                }
                String[] ea = emeletAjto(a.optString("emelet"));
                boolean ujEm = !ea[0].equals(emelet);
                emelet = ea[0];
                JSONArray nv = a.optJSONArray("nevek");
                int n = nv == null ? 0 : nv.length();
                sorok.add(new Object[]{"lakas", a, ujEm ? ea[0] : "", ea[1], n > 0 ? nv.optString(0) : "", true});
                for (int t = 1; t < n; t++) sorok.add(new Object[]{"lakas", a, "", "", nv.optString(t), false});
            }
            oszlopSzelesseg();
        } else {
            JSONObject a = kartyaAlb;
            JSONArray nv = a.optJSONArray("nevek");
            String nev = nv != null && nv.length() > 0 ? nv.optString(0) : "";
            String al = kartyaHaz;
            String hely = (a.optString("lep").isEmpty() ? "" : a.optString("lep") + " lph. ") + a.optString("emelet");
            if (!hely.trim().isEmpty()) al += " · " + hely.trim();
            if (!a.optString("m2").isEmpty()) al += " · " + a.optString("m2") + " m²";
            fejlec(nev, al);
            konyvFejbe(v -> megjNyit());
            JSONArray t = a.optJSONArray("tel"), e = a.optJSONArray("email"), c = a.optJSONArray("cim");
            for (int i = 0; t != null && i < t.length(); i++) sorok.add(new Object[]{"adat", "Telefon", telSzep(t.optString(i)), "tel", t.optString(i)});
            for (int i = 0; e != null && i < e.length(); i++) sorok.add(new Object[]{"adat", "E-mail", e.optString(i), "level", e.optString(i)});
            for (int i = 0; c != null && i < c.length(); i++) sorok.add(new Object[]{"adat", "Levelezési cím", c.optString(i), "", ""});
            for (int i = 1; nv != null && i < nv.length(); i++) sorok.add(new Object[]{"adat", "Tulajdonostárs", nv.optString(i), "", ""});
            egyKartya(kartyaHaz, egyenleg(kartyaHaz, a));
        }
        adapter.notifyDataSetChanged();
        lista.setSelection(0);
    }

    private void fejlec(String cim, String al) {
        TextView c = new TextView(this);
        c.setText(cim);
        c.setTypeface(serif);
        c.setTextColor(SOTET);
        c.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.046f);
        c.setPadding(0, Math.round(w * 0.01f), 0, Math.round(al == null ? w * 0.025f : w * 0.008f));
        fej.addView(c);
        if (al != null) {
            TextView t = new TextView(this);
            t.setText(al);
            t.setTextColor(SZURKE);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.03f);
            t.setPadding(0, 0, 0, Math.round(w * 0.028f));
            fej.addView(t);
        }
        int v = Math.max(2, Math.round(w * 0.0022f));
        View s = new View(this);
        s.setBackgroundColor(0xFFA894BC);
        fej.addView(s, new LinearLayout.LayoutParams(-1, v));
        View l = new View(this);
        l.setBackgroundColor(0xFFF4EEF8);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, v);
        lp.bottomMargin = Math.round(w * 0.015f);
        fej.addView(l, lp);
    }

    private void katt(int i) {
        Object[] s = sorok.get(i);
        switch ((String) s[0]) {
            case "haz":
                hazIdx = (Integer) s[1];
                szint = 1;
                mutat();
                break;
            case "talalat":
                kartya(hazak.optJSONObject((Integer) s[1]).optString("nev"), (JSONObject) s[2], 0);
                break;
            case "lakas":
                kartya(hazak.optJSONObject(hazIdx).optString("nev"), (JSONObject) s[1], 1);
                break;
            case "adat":
                if ("tel".equals(s[3])) hiv((String) s[4]);
                else if ("level".equals(s[3])) level((String) s[4], kartyaAlb);
                break;
            default:
        }
    }

    /** A hívókártyáról: egyből ennek a tulajdonosnak a kártyája. */
    private boolean hazbolNyitva;

    private void nyitKartya(String haz, String alb) {
        if (haz != null && alb == null) { // Könyvelésből: a ház lakásai (Kira 2026-12-16)
            for (int i = 0; i < hazak.length(); i++)
                if (haz.equals(hazak.optJSONObject(i).optString("nev"))) { hazIdx = i; hazbolNyitva = true; szint = 1; mutat(); return; }
            return;
        }
        if (haz == null || alb == null) return;
        for (int i = 0; i < hazak.length(); i++) {
            JSONObject h = hazak.optJSONObject(i);
            if (!haz.equals(h.optString("nev"))) continue;
            JSONArray al = h.optJSONArray("alb");
            for (int k = 0; al != null && k < al.length(); k++)
                if (alb.equals(al.optJSONObject(k).optString("id"))) { hazIdx = i; kartya(haz, al.optJSONObject(k), 1); return; }
        }
    }

    private void kartya(String haz, JSONObject a, int honnan) {
        kartyaHaz = haz;
        kartyaAlb = a;
        kartyaHonnan = honnan;
        szint = 2;
        mutat();
    }

    private void hiv(String szam) {
        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + szam.replaceAll("[^\\d+]", ""))));
    }

    /** Levélírás az appban: a levél mindig a lannabt.kapcsolat@gmail.com címről megy ki (Kira 2026-12-14). */
    private void level(String cim, JSONObject a) {
        JSONArray nv = a == null ? null : a.optJSONArray("nevek");
        levelNev = nv != null && nv.length() > 0 ? nv.optString(0) : "";
        levelCim = cim;
        levelLid = java.util.UUID.randomUUID().toString();
        levelHonnan = szint;
        targy.setText("");
        szoveg.setText("");
        kuldGomb.setEnabled(true);
        kuldGomb.setAlpha(1f);
        szint = 3;
        mutat();
        targy.requestFocus();
    }

    /** Szöveg írása + nyitott billentyűzet: a fejléc, feladó és tárgy elrejtve, hogy a szövegnek legyen helye. */
    private void irasNezet() {
        boolean rejt = szint == 3 && billNyitva && szoveg.hasFocus();
        int l = rejt ? View.GONE : View.VISIBLE;
        for (View v : urlapFelso) v.setVisibility(l);
        if (szint == 3) fej.setVisibility(l);
    }

    private void levelBezar() {
        szint = levelHonnan;
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(urlap.getWindowToken(), 0);
        mutat();
    }

    /** Erről a címről megy ki minden levél (a kapcsolat fiók segédprogramja küldi). */
    private static final String FELADO = "lannabt.kapcsolat@gmail.com";

    private void urlapEpit(LinearLayout tart) {
        urlap = new LinearLayout(this);
        urlap.setOrientation(LinearLayout.VERTICAL);
        urlap.setVisibility(View.GONE);
        TextView c1 = cimke("Feladó");
        urlap.addView(c1);
        TextView felado = szoveg(FELADO, kozepes, SOTET, 0.036f);
        felado.setPadding(0, 0, 0, Math.round(w * 0.005f));
        urlap.addView(felado);
        TextView c2 = cimke("Tárgy");
        urlap.addView(c2);
        targy = mezo(true);
        urlap.addView(targy, new LinearLayout.LayoutParams(-1, Math.round(w * 0.09f)));
        TextView c3 = cimke("Szöveg");
        urlap.addView(c3);
        urlapFelso.add(c1); urlapFelso.add(felado); urlapFelso.add(c2); urlapFelso.add(targy); urlapFelso.add(c3);
        szoveg = mezo(false);
        szoveg.setOnFocusChangeListener((v, f) -> irasNezet());
        urlap.addView(szoveg, new LinearLayout.LayoutParams(-1, 0, 1));
        kuldGomb = new TextView(this);
        kuldGomb.setText("Küldés");
        kuldGomb.setTypeface(kozepes);
        kuldGomb.setTextColor(0xFFF4EEF8);
        kuldGomb.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.036f);
        kuldGomb.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(w * 0.05f);
        g.setColor(SOTET);
        kuldGomb.setBackground(g);
        kuldGomb.setPadding(Math.round(w * 0.07f), 0, Math.round(w * 0.07f), 0);
        kuldGomb.setOnClickListener(v -> kuld());
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, Math.round(w * 0.1f));
        glp.gravity = Gravity.END;
        glp.topMargin = Math.round(w * 0.03f);
        urlap.addView(kuldGomb, glp);
        tart.addView(urlap, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private TextView cimke(String t) {
        TextView c = szoveg(t, null, SZURKE, 0.028f);
        c.setPadding(0, Math.round(w * 0.025f), 0, Math.round(w * 0.01f));
        return c;
    }

    private EditText mezo(boolean egysoros) {
        EditText e = new EditText(this);
        e.setTextColor(SOTET);
        e.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.036f);
        e.setSingleLine(egysoros);
        if (!egysoros) e.setGravity(Gravity.TOP | Gravity.START);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | (egysoros ? 0 : android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(w * 0.03f);
        g.setStroke(Math.max(2, Math.round(w * 0.0028f)), KONTUR);
        g.setColor(0x26FFFFFF);
        e.setBackground(g);
        int p = Math.round(w * 0.03f);
        e.setPadding(p, egysoros ? 0 : p, p, egysoros ? 0 : p);
        return e;
    }

    private void kuld() {
        String t = targy.getText().toString().trim(), sz = szoveg.getText().toString();
        if (sz.trim().isEmpty()) { szoveg.requestFocus(); return; }
        kuldGomb.setEnabled(false);
        kuldGomb.setAlpha(0.5f);
        new Thread(() -> {
            String hiba;
            try {
                JSONObject k = new JSONObject().put("muvelet", "telefon_level_kuldes").put("muvelet_id", "tel-level-" + levelLid).put("lid", levelLid)
                        .put("cimzett", levelCim).put("targy", t).put("szoveg", sz);
                JSONObject v = Api.hiv(this, k);
                hiba = v.optBoolean("siker") ? null : v.optString("hiba", "Nem sikerült elküldeni.");
            } catch (Exception e) {
                hiba = "Nem sikerült elküldeni (nincs net?).";
            }
            String h = hiba;
            runOnUiThread(() -> {
                if (h == null) {
                    android.widget.Toast.makeText(this, "Elküldve", android.widget.Toast.LENGTH_SHORT).show();
                    if (szint == 3) levelBezar();
                } else {
                    kuldGomb.setEnabled(true);
                    kuldGomb.setAlpha(1f);
                    new AlertDialog.Builder(this).setMessage(h).setPositiveButton("OK", null).show();
                }
            });
        }).start();
    }

    /** Ha egy elérhetőség van, rögtön hív/ír; ha több, választani lehet. */
    private void elerhetoseg(JSONArray l, boolean tel, JSONObject a) {
        if (l == null || l.length() == 0) return;
        if (l.length() == 1) { if (tel) hiv(l.optString(0)); else level(l.optString(0), a); return; }
        String[] t = new String[l.length()];
        for (int i = 0; i < t.length; i++) t[i] = tel ? telSzep(l.optString(i)) : l.optString(i);
        new AlertDialog.Builder(this).setItems(t, (d, i) -> { if (tel) hiv(l.optString(i)); else level(l.optString(i), a); }).show();
    }

    // ---------- segédek ----------

    private static String norm(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT);
    }

    private static boolean illik(JSONObject a, String nq, String szamok) {
        JSONArray nv = a.optJSONArray("nevek");
        for (int i = 0; nv != null && i < nv.length(); i++) if (norm(nv.optString(i)).contains(nq)) return true;
        JSONArray e = a.optJSONArray("email");
        for (int i = 0; e != null && i < e.length(); i++) if (norm(e.optString(i)).contains(nq)) return true;
        if (szamok.length() >= 3) {
            JSONArray t = a.optJSONArray("tel");
            for (int i = 0; t != null && i < t.length(); i++) if (t.optString(i).replaceAll("\\D", "").contains(szamok)) return true;
        }
        return false;
    }

    /** "06304007172" -> "06 30 400 7172"; "0612345678" -> "06 1 234 5678"; más formát nem bánt. */
    static String telSzep(String s) {
        String d = s.replaceAll("[^\\d+]", "");
        String elo;
        if (d.startsWith("+36")) { elo = "+36"; d = d.substring(3); }
        else if (d.startsWith("06")) { elo = "06"; d = d.substring(2); }
        else return s.trim();
        if (d.startsWith("1") && d.length() == 8) return elo + " 1 " + d.substring(1, 4) + " " + d.substring(4);
        if (d.length() == 9) return elo + " " + d.substring(0, 2) + " " + d.substring(2, 5) + " " + d.substring(5);
        if (d.length() == 8) return elo + " " + d.substring(0, 2) + " " + d.substring(2, 5) + " " + d.substring(5);
        return s.trim();
    }

    private static final String[] ROMAI = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};

    /** Emelet és ajtó szétválasztása ("II/4" -> "II.", "4"; "Fsz. 1." -> "Fszt.", "1"; "P.1.1.1." -> "", "P.1.1.1."). */
    static String[] emeletAjto(String s) {
        s = s == null ? "" : s.trim();
        String em, aj;
        java.util.regex.Matcher m;
        if (s.contains("/")) {
            int i = s.indexOf('/');
            em = s.substring(0, i).trim();
            aj = s.substring(i + 1).trim();
        } else if ((m = java.util.regex.Pattern.compile("^(?i)(fszt?\\.?|al\\.?|alagsor|garázs|pince|tetőtér|üzlet|\\d+\\.\\s*em\\.?)\\s*(\\S+)$").matcher(s)).find()) {
            em = m.group(1);
            aj = m.group(2);
        } else if (s.matches("^\\d+\\.?$")) {
            em = "";
            aj = s;
        } else {
            em = "";
            aj = s;
        }
        aj = aj.replaceAll("\\.$", "");
        String e = em.replaceAll("\\s*em\\.?$", "").replaceAll("\\.$", "").trim();
        if (e.matches("(?i)fszt?")) em = "Fsz.";
        else if (e.matches("\\d+")) { int n = Integer.parseInt(e); em = (n > 0 && n < ROMAI.length ? ROMAI[n] : e) + "."; }
        else if (e.matches("(?i)[IVX]+")) em = e.toUpperCase(Locale.ROOT) + ".";
        else if (e.matches("(?i)al")) em = "Al.";
        else if (!e.isEmpty()) em = e.substring(0, 1).toUpperCase(Locale.ROOT) + e.substring(1);
        else em = "";
        return new String[]{rovid(em), rovid(aj)};
    }

    /** Hosszú szint-/helyiségnevek rövidítése, hogy az emelet és ajtó oszlop keskeny maradjon. */
    private static final String[][] ROVIDITES = {
            {"fszt?\\.?|földszint", "Fsz."}, {"alagsor|al\\.?", "Al."}, {"garázs", "Gar."},
            {"tetőtér", "Tt."}, {"pince", "Pi."}, {"üzlet", "Üz."}, {"tároló", "Tár."},
            {"padlás", "Pad."}, {"magasföldszint|mfszt\\.?", "Mfsz."}, {"félemelet", "Fe."}, {"szuterén", "Sz."}};

    static String rovid(String s) {
        for (String[] r : ROVIDITES)
            s = s.replaceAll("(?iu)(?<![\\p{L}])(" + r[0] + ")(?![\\p{L}])", r[1]);
        return s;
    }

    private TextView szoveg(String t, Typeface tf, int szin, float meret) {
        TextView v = new TextView(this);
        v.setText(t);
        if (tf != null) v.setTypeface(tf);
        v.setTextColor(szin);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * meret);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }

    private View korIkon(int res, boolean teli, View.OnClickListener katt) {
        ImageView i = new ImageView(this);
        i.setImageResource(res);
        int p = Math.round(w * 0.022f);
        i.setPadding(p, p, p, p);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        if (teli) { g.setColor(0xFF2A1046); i.setColorFilter(0xFFF3ECFA); }
        else { g.setStroke(Math.max(2, Math.round(w * 0.0028f)), KONTUR); g.setColor(0x14FFFFFF); }
        i.setBackground(g);
        if (katt != null) i.setOnClickListener(katt);
        else { i.setClickable(false); i.setFocusable(false); }
        return i;
    }

    private LinearLayout.LayoutParams ikonHely() {
        int m = Math.round(w * 0.085f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m, m);
        lp.leftMargin = Math.round(w * 0.022f);
        return lp;
    }

    private void ikonok(LinearLayout sor, JSONObject a) {
        JSONArray t = a.optJSONArray("tel"), e = a.optJSONArray("email");
        if (t != null && t.length() > 0) sor.addView(korIkon(R.drawable.ikon_tel, false, v -> elerhetoseg(t, true, a)), ikonHely());
        if (e != null && e.length() > 0) sor.addView(korIkon(R.drawable.ikon_level, false, v -> elerhetoseg(e, false, a)), ikonHely());
    }

    // ---------- tulajdonosi megjegyzés (Kira 2026-12-16) ----------

    private LinearLayout megjLap, megjLista;
    private android.widget.ScrollView megjGorg;
    private TextView megjGomb;
    private EditText megjSzerk;
    /** null = lista; "" = új megjegyzés írása; más = annak a megjegyzésnek a szerkesztése */
    private String megjSzerkId = null;
    private String megjEredeti = "", megjNyitott = null;

    private String kartyaNev() {
        JSONArray nv = kartyaAlb == null ? null : kartyaAlb.optJSONArray("nevek");
        return nv != null && nv.length() > 0 ? nv.optString(0) : kartyaHaz;
    }

    /** A könyv (emberke nélkül) a kártya fejlécének jobb oldalán; mindig ugyanolyan. */
    private void konyvFejbe(View.OnClickListener katt) {
        if (fej.getChildCount() < 2) return;
        LinearLayout bal = new LinearLayout(this);
        bal.setOrientation(LinearLayout.VERTICAL);
        View c = fej.getChildAt(0), al = fej.getChildAt(1);
        fej.removeView(c);
        fej.removeView(al);
        bal.addView(c);
        bal.addView(al);
        LinearLayout sor = new LinearLayout(this);
        sor.setGravity(Gravity.CENTER_VERTICAL);
        sor.addView(bal, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView k = new ImageView(this);
        k.setImageResource(R.drawable.ikon_megjegyzes);
        k.setColorFilter(SOTET);
        int p = Math.round(w * 0.01f);
        k.setPadding(p, p, p, p);
        k.setOnClickListener(katt);
        int m = Math.round(w * 0.12f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m, m);
        lp.leftMargin = Math.round(w * 0.02f);
        sor.addView(k, lp);
        fej.addView(sor, 0, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Név, utána kis könyv, ha van megjegyzés. */
    private void nevKonyvvel(LinearLayout sor, String nev, float meret, boolean konyv) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = szoveg(nev, serif, SOTET, meret);
        b.addView(t, new LinearLayout.LayoutParams(-2, -2, 0));
        if (konyv) {
            ImageView k = new ImageView(this);
            k.setImageResource(R.drawable.ikon_megjegyzes);
            k.setColorFilter(SOTET);
            int m = Math.round(w * meret * 1.25f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m, m);
            lp.leftMargin = Math.round(w * 0.015f);
            b.addView(k, lp);
            t.setMaxWidth(Math.round(w * 0.5f));
        }
        sor.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void megjEpit(LinearLayout tart) {
        megjLap = new LinearLayout(this);
        megjLap.setOrientation(LinearLayout.VERTICAL);
        megjLap.setVisibility(View.GONE);
        megjGorg = new android.widget.ScrollView(this);
        megjGorg.setVerticalScrollBarEnabled(false);
        megjGorg.setOverScrollMode(View.OVER_SCROLL_NEVER);
        megjLista = new LinearLayout(this);
        megjLista.setOrientation(LinearLayout.VERTICAL);
        megjGorg.addView(megjLista);
        megjLap.addView(megjGorg, new LinearLayout.LayoutParams(-1, 0, 1));
        megjSzerk = mezo(false);
        megjLap.addView(megjSzerk, new LinearLayout.LayoutParams(-1, 0, 1));
        megjGomb = new TextView(this);
        megjGomb.setTypeface(kozepes);
        megjGomb.setTextColor(0xFFF4EEF8);
        megjGomb.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.036f);
        megjGomb.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(w * 0.05f);
        g.setColor(SOTET);
        megjGomb.setBackground(g);
        megjGomb.setPadding(Math.round(w * 0.07f), 0, Math.round(w * 0.07f), 0);
        megjGomb.setOnClickListener(v -> { if (megjSzerkId != null) { megjMent(); megjListaMod(); } else megjIrni(""); });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, Math.round(w * 0.1f));
        glp.gravity = Gravity.END;
        glp.topMargin = Math.round(w * 0.03f);
        megjLap.addView(megjGomb, glp);
        tart.addView(megjLap, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void megjNyit() {
        megjNyitott = null;
        szint = 4;
        mutat();
        if (TulMegj.van(this, kartyaHaz, kartyaAlb.optString("id"))) megjListaMod(); else megjIrni(""); // üresen rögtön írni lehet
    }

    /** A lakás megjegyzései: dátum + 3 sor; koppintásra lenyílik, alatta Szerkesztés és kuka. */
    private void megjListaMod() {
        megjSzerkId = null;
        megjGorg.setVisibility(View.VISIBLE);
        megjSzerk.setVisibility(View.GONE);
        megjGomb.setText("Új megjegyzés");
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(megjLap.getWindowToken(), 0);
        megjRajz();
    }

    private void megjRajz() {
        megjLista.removeAllViews();
        List<JSONObject> l = TulMegj.lista(this, kartyaHaz, kartyaAlb.optString("id"));
        for (int n = 0; n < l.size(); n++) {
            JSONObject x = l.get(n);
            boolean nyitva = x.optString("id").equals(megjNyitott);
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            int p = Math.round(w * 0.025f);
            b.setPadding(0, p, 0, p);
            TextView d = szoveg((x.optBoolean("rogzitve") ? "📌 " : "") + TulMegj.datum(x.optString("letrehozva")), null, SZURKE, 0.028f);
            b.addView(d);
            TextView t = new TextView(this);
            t.setText(x.optString("szoveg"));
            t.setTextColor(SOTET);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.036f);
            t.setLineSpacing(0, 1.12f);
            t.setPadding(0, Math.round(w * 0.006f), 0, 0);
            if (!nyitva) { t.setMaxLines(3); t.setEllipsize(TextUtils.TruncateAt.END); }
            else t.setTextIsSelectable(true);
            b.addView(t);
            if (nyitva) {
                LinearLayout gs = new LinearLayout(this);
                gs.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                gs.setPadding(0, Math.round(w * 0.02f), 0, 0);
                View kuka = korIkon(R.drawable.ikon_kuka, false, v -> new AlertDialog.Builder(this).setMessage("Törlöd ezt a megjegyzést?")
                        .setPositiveButton("Törlés", (dd, ii) -> { TulMegj.torol(this, x); megjNyitott = null; megjRajz(); megjFeltolt(); })
                        .setNegativeButton("Mégse", null).show());
                gs.addView(kuka, ikonHely());
                boolean rg = x.optBoolean("rogzitve");
                TextView rog = szoveg(rg ? "Levétel" : "Rögzítés", kozepes, SOTET, 0.033f);
                rog.setGravity(Gravity.CENTER);
                GradientDrawable rgd = new GradientDrawable();
                rgd.setCornerRadius(w * 0.045f);
                rgd.setStroke(Math.max(2, Math.round(w * 0.0028f)), KONTUR);
                rgd.setColor(0x14FFFFFF);
                rog.setBackground(rgd);
                rog.setPadding(Math.round(w * 0.05f), 0, Math.round(w * 0.05f), 0);
                rog.setOnClickListener(v -> { TulMegj.rogzit(this, x, !rg); megjRajz(); megjFeltolt(); });
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, Math.round(w * 0.085f));
                rlp.leftMargin = Math.round(w * 0.025f);
                gs.addView(rog, rlp);
                TextView sz = szoveg("Szerkesztés", kozepes, SOTET, 0.033f);
                sz.setGravity(Gravity.CENTER);
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(w * 0.045f);
                g.setStroke(Math.max(2, Math.round(w * 0.0028f)), KONTUR);
                g.setColor(0x14FFFFFF);
                sz.setBackground(g);
                sz.setPadding(Math.round(w * 0.05f), 0, Math.round(w * 0.05f), 0);
                sz.setOnClickListener(v -> megjIrni(x.optString("id")));
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, Math.round(w * 0.085f));
                slp.leftMargin = Math.round(w * 0.025f);
                gs.addView(sz, slp);
                b.addView(gs);
            }
            b.setOnClickListener(v -> { megjNyitott = nyitva ? null : x.optString("id"); megjRajz(); });
            if (n > 0) {
                View vo = new View(this);
                vo.setBackgroundColor(VONAL);
                megjLista.addView(vo, new LinearLayout.LayoutParams(-1, Math.max(2, Math.round(w * 0.002f))));
            }
            megjLista.addView(b, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /** Írás: id "" = új megjegyzés, egyébként annak a szerkesztése. */
    private void megjIrni(String id) {
        megjSzerkId = id;
        megjEredeti = "";
        if (!id.isEmpty())
            for (JSONObject x : TulMegj.lista(this, kartyaHaz, kartyaAlb.optString("id")))
                if (id.equals(x.optString("id"))) megjEredeti = x.optString("szoveg");
        megjSzerk.setText(megjEredeti);
        megjGorg.setVisibility(View.GONE);
        megjSzerk.setVisibility(View.VISIBLE);
        megjGomb.setText("Mentés");
        megjSzerk.requestFocus();
        megjSzerk.setSelection(megjSzerk.length());
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(megjSzerk, 0);
    }

    /** Mentés a telefonon, feltöltés a háttérben (net nélkül később). Üres új megjegyzés nem mentődik. */
    private void megjMent() {
        if (megjSzerkId == null) return;
        String uj = megjSzerk.getText().toString().trim();
        if (uj.equals(megjEredeti.trim())) return;
        if (megjSzerkId.isEmpty() && uj.isEmpty()) return;
        String id = megjSzerkId.isEmpty() ? TulMegj.ujId() : megjSzerkId;
        TulMegj.ment(this, id, kartyaHaz, kartyaAlb.optString("id"), kartyaNev(), uj);
        megjNyitott = uj.isEmpty() ? null : id;
        megjFeltolt();
    }

    private void megjFeltolt() {
        new Thread(() -> { try { TulMegj.frissit(this); } catch (Exception ignored) { } }).start();
    }

    /** Vissza: írás közben a változás mentődik (mint a jegyzeteknél) és a lista jön; a listából a kártya. */
    private void megjBezar() {
        if (megjSzerkId != null) {
            megjMent();
            if (TulMegj.van(this, kartyaHaz, kartyaAlb.optString("id"))) { megjListaMod(); return; }
        }
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(megjLap.getWindowToken(), 0);
        szint = 2;
        mutat();
    }

    // ---------- egyenlegek ----------

    private static final int PIROS = 0xFF9B1C3A, ZOLD = 0xFF2F6B3A;

    private JSONObject egyenleg(String haz, JSONObject a) {
        Object[] h = egyenlegek.get(haz);
        if (h == null) return null;
        @SuppressWarnings("unchecked") Map<String, JSONObject> m = (Map<String, JSONObject>) h[1];
        return m.get(a.optString("id"));
    }

    private String egyHo(String haz) {
        Object[] h = egyenlegek.get(haz);
        return h == null ? "" : (String) h[0];
    }

    private static String ft(double v) {
        java.text.NumberFormat f = java.text.NumberFormat.getIntegerInstance(new Locale("hu", "HU"));
        return (v < 0 ? "−" : "") + f.format(Math.round(Math.abs(v))) + " Ft";
    }

    private static final String[] HONAPOK = {"", "január", "február", "március", "április", "május", "június", "július", "augusztus", "szeptember", "október", "november", "december"};

    private static String hoNev(String ho, boolean kicsi) {
        try {
            String n = HONAPOK[Integer.parseInt(ho.substring(5, 7))];
            return kicsi ? n : Character.toUpperCase(n.charAt(0)) + n.substring(1);
        } catch (Exception e) { return ho; }
    }

    /** Egyenlegközlő a kártya alján: bemélyedő csík, felirat, egyenleg, összesítő, hónapok. */
    private void egyKartya(String haz, JSONObject e) {
        if (e == null) return;
        sorok.add(new Object[]{"egyfej"});
        double v = e.optDouble("egyenleg");
        String ho = egyHo(haz);
        String cimke = (v < 0 ? "Tartozás" : v > 0 ? "Túlfizetés" : "Egyenleg") + (ho.isEmpty() ? "" : " · " + hoNev(ho, true) + " végéig");
        sorok.add(new Object[]{"egynagy", cimke, ft(Math.abs(v)), v < 0 ? PIROS : v > 0 ? ZOLD : SOTET});
        if (e.has("kk")) sorok.add(new Object[]{"egysor", "Havi közös költség", ft(e.optDouble("kk"))});
        if (e.has("nyito")) sorok.add(new Object[]{"egysor", "Nyitó egyenleg", ft(e.optDouble("nyito"))});
        JSONObject u = e.optJSONObject("utolsoBefizetes");
        if (u != null && !u.optString("datum").isEmpty())
            sorok.add(new Object[]{"egysor", "Utolsó befizetés", u.optString("datum").replace('-', '.') + ". · " + ft(u.optDouble("osszeg"))});
        JSONArray h = e.optJSONArray("havi");
        if (h != null && h.length() > 0) {
            sorok.add(new Object[]{"lepcso", "Hónapok"});
            sorok.add(new Object[]{"egyho", "", "előírás", "befizetés", SZURKE});
            for (int i = 0; i < h.length(); i++) {
                JSONObject x = h.optJSONObject(i);
                if (x == null) continue;
                double el = x.optDouble("eloiras", 0), bf = x.optDouble("befizetve", 0);
                sorok.add(new Object[]{"egyho", hoNev(x.optString("ho"), false), ft(el), ft(bf), bf + 0.5 < el ? PIROS : SOTET});
            }
        }
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return sorok.size(); }
        @Override public Object getItem(int i) { return sorok.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean isEnabled(int i) { String t = (String) sorok.get(i)[0]; return !"lepcso".equals(t) && !t.startsWith("egy"); }

        @Override
        public View getView(int i, View regi, ViewGroup szulo) {
            Object[] s = sorok.get(i);
            LinearLayout sor = new LinearLayout(TulajdonosokActivity.this);
            sor.setOrientation(LinearLayout.HORIZONTAL);
            sor.setGravity(Gravity.CENTER_VERTICAL);
            int fp = Math.round(w * 0.022f);
            sor.setPadding(0, fp, 0, fp);
            sor.setMinimumHeight(Math.round(w * 0.1f));
            switch ((String) s[0]) {
                case "haz": {
                    JSONObject h = hazak.optJSONObject((Integer) s[1]);
                    sor.addView(szoveg(h.optString("nev"), kozepes, SOTET, 0.036f), new LinearLayout.LayoutParams(0, -2, 1));
                    JSONArray al = h.optJSONArray("alb");
                    sor.addView(szoveg(String.valueOf(al == null ? 0 : al.length()), null, SZURKE, 0.028f));
                    TextView ny = szoveg("›", null, SZURKE, 0.05f);
                    ny.setPadding(Math.round(w * 0.03f), 0, Math.round(w * 0.01f), Math.round(w * 0.006f));
                    sor.addView(ny);
                    break;
                }
                case "talalat": {
                    JSONObject h = hazak.optJSONObject((Integer) s[1]);
                    JSONObject a = (JSONObject) s[2];
                    LinearLayout ket = new LinearLayout(TulajdonosokActivity.this);
                    ket.setOrientation(LinearLayout.VERTICAL);
                    JSONArray nv = a.optJSONArray("nevek");
                    LinearLayout nsor = new LinearLayout(TulajdonosokActivity.this);
                    nsor.setGravity(Gravity.CENTER_VERTICAL);
                    nevKonyvvel(nsor, nv != null && nv.length() > 0 ? TextUtils.join(", ", jsonLista(nv)) : "", 0.035f, TulMegj.van(TulajdonosokActivity.this, h.optString("nev"), a.optString("id")));
                    ket.addView(nsor, new LinearLayout.LayoutParams(-1, -2));
                    String hely = (a.optString("lep").isEmpty() ? "" : a.optString("lep") + " ") + a.optString("emelet");
                    TextView al = szoveg(h.optString("nev") + (hely.trim().isEmpty() ? "" : " · " + hely.trim()), null, SZURKE, 0.028f);
                    al.setPadding(0, Math.round(w * 0.006f), 0, 0);
                    ket.addView(al);
                    sor.addView(ket, new LinearLayout.LayoutParams(0, -2, 1));
                    ikonok(sor, a);
                    break;
                }
                case "lepcso": {
                    sor.setMinimumHeight(0);
                    sor.setPadding(0, Math.round(w * 0.02f), 0, Math.round(w * 0.008f));
                    sor.addView(szoveg((String) s[1], kozepes, SZURKE, 0.028f));
                    break;
                }
                case "lakas": {
                    JSONObject a = (JSONObject) s[1];
                    if (emSzel > 0) sor.addView(szoveg((String) s[2], szuk, SZURKE, EM_MERET), new LinearLayout.LayoutParams(emSzel, -2));
                    if (ajSzel > 0) sor.addView(szoveg((String) s[3], szuk, SZURKE, 0.028f), new LinearLayout.LayoutParams(ajSzel, -2));
                    nevKonyvvel(sor, (String) s[4], 0.034f, (Boolean) s[5] && TulMegj.van(TulajdonosokActivity.this, hazak.optJSONObject(hazIdx).optString("nev"), a.optString("id")));
                    if ((Boolean) s[5]) ikonok(sor, a);
                    break;
                }
                case "egyfej": {
                    LinearLayout ket = new LinearLayout(TulajdonosokActivity.this);
                    ket.setOrientation(LinearLayout.VERTICAL);
                    int v = Math.max(2, Math.round(w * 0.0022f));
                    View sot = new View(TulajdonosokActivity.this);
                    sot.setBackgroundColor(0xFFA894BC);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, v);
                    slp.topMargin = Math.round(w * 0.03f);
                    ket.addView(sot, slp);
                    View vil = new View(TulajdonosokActivity.this);
                    vil.setBackgroundColor(0xFFF4EEF8);
                    ket.addView(vil, new LinearLayout.LayoutParams(-1, v));
                    TextView c = szoveg("Egyenlegközlő", serif, SOTET, 0.042f);
                    c.setPadding(0, Math.round(w * 0.03f), 0, 0);
                    ket.addView(c);
                    sor.setPadding(0, 0, 0, 0);
                    sor.addView(ket, new LinearLayout.LayoutParams(-1, -2));
                    break;
                }
                case "egynagy": {
                    LinearLayout ket = new LinearLayout(TulajdonosokActivity.this);
                    ket.setOrientation(LinearLayout.VERTICAL);
                    ket.addView(szoveg((String) s[1], null, SZURKE, 0.028f));
                    TextView e = szoveg((String) s[2], serif, (Integer) s[3], 0.07f);
                    e.setPadding(0, Math.round(w * 0.004f), 0, Math.round(w * 0.01f));
                    ket.addView(e);
                    sor.addView(ket, new LinearLayout.LayoutParams(0, -2, 1));
                    break;
                }
                case "egysor": {
                    sor.setMinimumHeight(Math.round(w * 0.085f));
                    sor.setPadding(0, Math.round(w * 0.014f), 0, Math.round(w * 0.014f));
                    sor.addView(szoveg((String) s[1], null, SZURKE, 0.03f), new LinearLayout.LayoutParams(0, -2, 1));
                    sor.addView(szoveg((String) s[2], kozepes, SOTET, 0.033f));
                    break;
                }
                case "egyho": {
                    sor.setMinimumHeight(Math.round(w * 0.08f));
                    sor.setPadding(0, Math.round(w * 0.012f), 0, Math.round(w * 0.012f));
                    sor.addView(szoveg((String) s[1], kozepes, SOTET, 0.031f), new LinearLayout.LayoutParams(0, -2, 1));
                    TextView el = szoveg((String) s[2], szuk, SZURKE, 0.03f);
                    el.setGravity(Gravity.END);
                    sor.addView(el, new LinearLayout.LayoutParams(Math.round(w * 0.2f), -2));
                    TextView bf = szoveg((String) s[3], szuk, (Integer) s[4], 0.03f);
                    bf.setGravity(Gravity.END);
                    sor.addView(bf, new LinearLayout.LayoutParams(Math.round(w * 0.2f), -2));
                    break;
                }
                case "adat": {
                    LinearLayout ket = new LinearLayout(TulajdonosokActivity.this);
                    ket.setOrientation(LinearLayout.VERTICAL);
                    ket.addView(szoveg((String) s[1], null, SZURKE, 0.028f));
                    TextView e = szoveg((String) s[2], kozepes, SOTET, 0.037f);
                    e.setSingleLine(false);
                    e.setPadding(0, Math.round(w * 0.006f), 0, 0);
                    ket.addView(e);
                    sor.addView(ket, new LinearLayout.LayoutParams(0, -2, 1));
                    if ("tel".equals(s[3])) sor.addView(korIkon(R.drawable.ikon_tel, true, null), ikonHely());
                    else if ("level".equals(s[3])) sor.addView(korIkon(R.drawable.ikon_level, true, null), ikonHely());
                    break;
                }
                default:
            }
            return sor;
        }
    }

    /** Emelet és ajtó oszlop szélessége a ház leghosszabb szövegéhez igazítva; üres oszlop nem foglal helyet. */
    private int emSzel, ajSzel;

    private void oszlopSzelesseg() {
        android.graphics.Paint pe = new android.graphics.Paint(), pa = new android.graphics.Paint();
        pe.setTypeface(szuk);
        pe.setTextSize(w * EM_MERET);
        pa.setTypeface(szuk);
        pa.setTextSize(w * 0.028f);
        float em = 0, aj = 0;
        for (Object[] s : sorok) {
            if (!"lakas".equals(s[0])) continue;
            em = Math.max(em, pe.measureText((String) s[2]));
            aj = Math.max(aj, pa.measureText((String) s[3]));
        }
        emSzel = em > 0 ? Math.round(em + w * 0.006f) : 0;
        ajSzel = aj > 0 ? Math.round(aj + w * 0.014f) : 0;
    }

    /** Emelet jelzés betűmérete (a képernyőszélesség arányában): kicsi, hogy az első oszlop keskeny legyen. */
    private static final float EM_MERET = 0.024f;

    private static List<String> jsonLista(JSONArray a) {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(a.optString(i));
        return l;
    }
}
