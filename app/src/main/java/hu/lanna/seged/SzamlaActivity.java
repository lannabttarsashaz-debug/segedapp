package hu.lanna.seged;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Fotó → számla (Kira 2026-12-11/12, 1–8), mint a Számlamentő: fotó (több oldal is) → a program kiolvassa
 * a házat, szállítót, összeget, sorszámot, dátumot → Kira csak a hiányzót / rosszat javítja → Mentés:
 * a ház hónapjának Számlák mappájába, szabványos névvel, P jellel. KP: a pénztár egyenlege látszik, ha nincs
 * rá fedezet, piros, és csak a „Megkérdezem” ment (KP + kérdés a Könyvelésbe).
 */
public class SzamlaActivity extends Activity {
    private static final int FOTO = 7;

    private String lid;
    private final List<File> oldalak = new ArrayList<>();
    private Uri fotoUri;
    private boolean olvasva = false;

    private LinearLayout kepsor;
    private TextView allapot, hazGomb, pzSor;
    private AutoCompleteTextView szallito, gkod;
    private EditText osszeg, sorszam, datum;
    private CheckBox kp;
    private LinearLayout kpSor;
    private Button keszpenz, kartya, mentes, megkerdezem;
    private String haz = "";
    private String eredetiOsszeg = "";
    private Long penztar = null;
    private String penztarHaz = "";
    private final List<String> gkodLista = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Számla");
        lid = b != null ? b.getString("lid") : null;
        if (lid == null) lid = "s" + Tar.ujLid().substring(1);
        if (b != null) {
            fotoUri = b.getParcelable("fotoUri");
            for (String s : b.getStringArrayList("oldalak") == null ? new ArrayList<String>() : b.getStringArrayList("oldalak")) oldalak.add(new File(s));
            olvasva = b.getBoolean("olvasva");
        }
        epit();
        adatokBetolt();
        elakadtakMutat();
        if (b == null) {
            Intent i = getIntent();
            List<Uri> kapott = new ArrayList<>();
            if (Intent.ACTION_SEND.equals(i.getAction())) {
                Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
                if (u != null) kapott.add(u);
            } else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
                ArrayList<Uri> l = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if (l != null) kapott.addAll(l);
            }
            if (!kapott.isEmpty()) kepekBe(kapott, false);
            else fotoz();
        } else kepsorRajzol();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("lid", lid);
        b.putParcelable("fotoUri", fotoUri);
        ArrayList<String> l = new ArrayList<>();
        for (File f : oldalak) l.add(f.getAbsolutePath());
        b.putStringArrayList("oldalak", l);
        b.putBoolean("olvasva", olvasva);
    }

    // ---------------- Felület ----------------

    private void epit() {
        ScrollView sv = new ScrollView(this);
        LinearLayout d = new LinearLayout(this);
        d.setOrientation(LinearLayout.VERTICAL);
        int p = Kinezet.dp(this, 16);
        d.setPadding(p, p, p, p);
        sv.addView(d);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        kepsor = new LinearLayout(this);
        kepsor.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(kepsor);
        d.addView(hs);

        allapot = new TextView(this);
        allapot.setTextColor(Kinezet.SZURKE);
        allapot.setPadding(0, Kinezet.dp(this, 8), 0, 0);
        allapot.setVisibility(View.GONE);
        d.addView(allapot);

        hazGomb = mezo(d, "Ház");
        hazGomb.setOnClickListener(v -> HazValaszto.mutat(this, h -> { haz = h; hazGomb.setText(h); frissit(); }));

        szallito = new AutoCompleteTextView(this);
        szallito.setSingleLine(true);
        szallito.setThreshold(1);
        cimkeEs(d, "Szállító", szallito);

        osszeg = new EditText(this);
        osszeg.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        cimkeEs(d, "Összeg (Ft)", osszeg);

        sorszam = new EditText(this);
        sorszam.setSingleLine(true);
        cimkeEs(d, "Sorszám", sorszam);

        datum = new EditText(this);
        datum.setFocusable(false);
        datum.setOnClickListener(v -> datumValaszt());
        cimkeEs(d, "Dátum", datum);

        gkod = new AutoCompleteTextView(this);
        gkod.setSingleLine(true);
        gkod.setThreshold(1);
        gkod.setOnClickListener(v -> gkod.showDropDown());
        cimkeEs(d, "G-kód", gkod);

        kp = new CheckBox(this);
        kp.setText("KP (pénztárból fizetve)");
        kp.setTextSize(16);
        LinearLayout.LayoutParams kpl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        kpl.topMargin = Kinezet.dp(this, 14);
        d.addView(kp, kpl);

        kpSor = new LinearLayout(this);
        kpSor.setOrientation(LinearLayout.HORIZONTAL);
        kpSor.setGravity(Gravity.CENTER_VERTICAL);
        keszpenz = new Button(this);
        keszpenz.setText("Készpénz");
        kartya = new Button(this);
        kartya.setText("Kártya");
        pzSor = new TextView(this);
        pzSor.setTextSize(16);
        pzSor.setPadding(Kinezet.dp(this, 12), 0, 0, 0);
        kpSor.addView(keszpenz);
        kpSor.addView(kartya);
        kpSor.addView(pzSor);
        kpSor.setVisibility(View.GONE);
        d.addView(kpSor);
        // Magyar kerekítés készpénznél (1–2 le, 3–7 → 5, 8–9 fel), kártyánál a pontos összeg (Számlamentő 0.6.81).
        keszpenz.setOnClickListener(v -> { if (eredetiOsszeg.isEmpty()) eredetiOsszeg = osszeg.getText().toString(); osszeg.setText(kerek5(eredetiOsszeg)); jelol(keszpenz, kartya); frissit(); });
        kartya.setOnClickListener(v -> { if (!eredetiOsszeg.isEmpty()) osszeg.setText(eredetiOsszeg); jelol(kartya, keszpenz); frissit(); });
        kp.setOnCheckedChangeListener((c, be) -> frissit());

        LinearLayout gombok = new LinearLayout(this);
        gombok.setOrientation(LinearLayout.HORIZONTAL);
        gombok.setGravity(Gravity.END);
        gombok.setPadding(0, Kinezet.dp(this, 20), 0, Kinezet.dp(this, 40));
        Button oldal = new Button(this);
        oldal.setText("+ Oldal");
        oldal.setOnClickListener(v -> fotoz());
        gombok.addView(oldal);
        megkerdezem = new Button(this);
        megkerdezem.setText("Megkérdezem");
        megkerdezem.setVisibility(View.GONE);
        megkerdezem.setOnClickListener(v -> ment(true));
        gombok.addView(megkerdezem);
        mentes = new Button(this);
        mentes.setText("Mentés");
        mentes.setOnClickListener(v -> ment(false));
        gombok.addView(mentes);
        d.addView(gombok);

        TextWatcher w = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { frissit(); }
        };
        for (EditText e : new EditText[]{szallito, osszeg, sorszam, datum, gkod}) e.addTextChangedListener(w);
        setContentView(sv);
        frissit();
    }

    private TextView mezo(LinearLayout d, String cimke) {
        TextView t = new TextView(this);
        t.setTextSize(18);
        t.setTextColor(Kinezet.SOTET);
        t.setPadding(Kinezet.dp(this, 4), Kinezet.dp(this, 10), 0, Kinezet.dp(this, 10));
        cimkeEs(d, cimke, t);
        return t;
    }

    private void cimkeEs(LinearLayout d, String cimke, View v) {
        TextView c = new TextView(this);
        c.setText(cimke);
        c.setTextSize(13);
        c.setTextColor(Kinezet.SZURKE);
        c.setPadding(0, Kinezet.dp(this, 12), 0, 0);
        d.addView(c);
        d.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void jelol(Button be, Button ki) {
        be.setTypeface(Typeface.DEFAULT_BOLD);
        be.setTextColor(Kinezet.LILA);
        ki.setTypeface(Typeface.DEFAULT);
        ki.setTextColor(Kinezet.SOTET);
    }

    private static final int HIANY = Color.parseColor("#FFF6D6");

    private void frissit() {
        boolean k = kp.isChecked();
        kpSor.setVisibility(k ? View.VISIBLE : View.GONE);
        if (k && !haz.isEmpty() && !haz.equals(penztarHaz)) penztarKer(haz);
        long o = szam(osszeg.getText().toString());
        boolean nincsPenz = k && penztar != null && o > 0 && o > penztar;
        if (k && penztar != null && haz.equals(penztarHaz)) {
            pzSor.setText("Pénztár: " + ezres(penztar) + " Ft");
            pzSor.setTextColor(nincsPenz ? Color.parseColor("#C62828") : Kinezet.SOTET);
        } else pzSor.setText("");
        hazGomb.setBackgroundColor(haz.isEmpty() ? HIANY : Color.TRANSPARENT);
        if (haz.isEmpty()) hazGomb.setText(" ");
        szallito.setBackgroundColor(ures(szallito) ? HIANY : Color.TRANSPARENT);
        osszeg.setBackgroundColor(ures(osszeg) ? HIANY : Color.TRANSPARENT);
        datum.setBackgroundColor(ures(datum) ? HIANY : Color.TRANSPARENT);
        boolean hiany = haz.isEmpty() || ures(szallito) || ures(osszeg) || ures(datum) || oldalak.isEmpty();
        mentes.setVisibility(nincsPenz ? View.GONE : View.VISIBLE);
        mentes.setEnabled(!hiany);
        megkerdezem.setVisibility(nincsPenz ? View.VISIBLE : View.GONE);
        megkerdezem.setEnabled(!hiany);
    }

    private static boolean ures(EditText e) { return e.getText().toString().trim().isEmpty(); }

    private static long szam(String s) {
        String t = s == null ? "" : s.replaceAll("[^0-9-]", "");
        try { return t.isEmpty() || "-".equals(t) ? 0 : Long.parseLong(t); } catch (Exception e) { return 0; }
    }

    private static String ezres(long n) {
        return NumberFormat.getIntegerInstance(new Locale("hu", "HU")).format(n);
    }

    private static String kerek5(String s) {
        long n = szam(s);
        long v = ((n % 10) + 10) % 10, b = n - v;
        return String.valueOf(v <= 2 ? b : v <= 7 ? b + 5 : b + 10);
    }

    private void allapotIr(String s) {
        allapot.setText(s);
        allapot.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void datumValaszt() {
        Calendar c = Calendar.getInstance();
        String s = datum.getText().toString();
        if (s.matches("\\d{4}-\\d{2}-\\d{2}")) c.set(Integer.parseInt(s.substring(0, 4)), Integer.parseInt(s.substring(5, 7)) - 1, Integer.parseInt(s.substring(8, 10)));
        new DatePickerDialog(this, (v, y, m, d) -> datum.setText(String.format(Locale.ROOT, "%04d-%02d-%02d", y, m + 1, d)),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    // ---------------- Fotók ----------------

    private void fotoz() {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "lanna_szamla_" + System.currentTimeMillis() + ".jpg");
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LANNA");
            fotoUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, fotoUri);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, FOTO);
        } catch (Exception e) {
            Toast.makeText(this, "A kamerát nem tudom elindítani.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int k, int r, Intent data) {
        super.onActivityResult(k, r, data);
        if (k != FOTO) return;
        Uri u = fotoUri;
        fotoUri = null;
        if (u == null) return;
        if (r != RESULT_OK) {
            try { getContentResolver().delete(u, null, null); } catch (Exception ignored) { }
            if (oldalak.isEmpty()) finish();
            return;
        }
        List<Uri> l = new ArrayList<>();
        l.add(u);
        kepekBe(l, true);
    }

    /** A fotók feldolgozása (kicsinyítés, forgatás) háttérben; a kamera saját fotóját utána töröljük a Galériából. */
    private void kepekBe(List<Uri> uk, boolean torold) {
        allapotIr("Fotó feldolgozása…");
        new Thread(() -> {
            String hiba = null;
            for (Uri u : uk) {
                try {
                    File f = new File(Szamlak.mappa(this), lid + "_" + (oldalak.size() + 1) + "_" + System.currentTimeMillis() + ".jpg");
                    SzamlaPdf.kepMent(getContentResolver(), u, f);
                    synchronized (oldalak) { oldalak.add(f); }
                } catch (Exception e) { hiba = e.getMessage(); }
                if (torold) try { getContentResolver().delete(u, null, null); } catch (Exception ignored) { }
            }
            final String h = hiba;
            runOnUiThread(() -> {
                kepsorRajzol();
                allapotIr(h == null ? "" : h);
                frissit();
                if (!olvasva && !oldalak.isEmpty()) olvas();
            });
        }).start();
    }

    private void kepsorRajzol() {
        kepsor.removeAllViews();
        int m = Kinezet.dp(this, 110);
        for (int i = 0; i < oldalak.size(); i++) {
            File f = oldalak.get(i);
            ImageView iv = new ImageView(this);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 8;
            iv.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath(), o));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable keret = new GradientDrawable();
            keret.setStroke(Kinezet.dp(this, 1), Kinezet.VONAL);
            iv.setBackground(keret);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m, Math.round(m * 1.41f));
            lp.setMargins(0, 0, Kinezet.dp(this, 8), 0);
            final int idx = i;
            iv.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this).setMessage("Kiveszed ezt az oldalt?")
                        .setPositiveButton("Kiveszem", (d, w) -> { File x = oldalak.remove(idx); x.delete(); kepsorRajzol(); frissit(); })
                        .setNegativeButton("Mégse", null).show();
                return true;
            });
            kepsor.addView(iv, lp);
        }
    }

    // ---------------- Szerver ----------------

    private void adatokBetolt() {
        // Ami legutóbb jött, azonnal (net nélkül is), aztán frissen.
        listakBeallit(Tar.p(this).getString("szamla_adatok", ""));
        new Thread(() -> {
            try {
                JSONObject v = Api.hiv(this, new JSONObject().put("muvelet", "telefon_szamla_adatok"));
                if (v.optBoolean("siker")) {
                    Tar.p(this).edit().putString("szamla_adatok", v.toString()).apply();
                    runOnUiThread(() -> listakBeallit(v.toString()));
                }
            } catch (Exception ignored) { }
        }).start();
    }

    private void listakBeallit(String s) {
        if (s == null || s.isEmpty()) return;
        try {
            JSONObject v = new JSONObject(s);
            List<String> sz = new ArrayList<>();
            JSONArray a = v.optJSONArray("szallitok");
            for (int i = 0; a != null && i < a.length(); i++) sz.add(a.optString(i));
            szallito.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, sz));
            gkodLista.clear();
            JSONArray g = v.optJSONArray("gkodok");
            for (int i = 0; g != null && i < g.length(); i++) {
                JSONObject x = g.optJSONObject(i);
                if (x != null) gkodLista.add(x.optString("kod") + " " + x.optString("nev"));
            }
            gkod.setAdapter(new SzuroAdapter(gkodLista));
        } catch (Exception ignored) { }
    }

    /** Az első oldal kiolvasása a szerveren (Google szövegfelismerés + a Számlamentő szabályai). */
    private void olvas() {
        olvasva = true;
        File elso = oldalak.get(0);
        allapotIr("Olvasom a számlát…");
        new Thread(() -> {
            String hiba = null;
            JSONObject v = null;
            try {
                v = Api.hiv(this, new JSONObject().put("muvelet", "telefon_szamla_olvas")
                        .put("kep", Base64.encodeToString(SzamlaPdf.olvas(elso), Base64.NO_WRAP)).put("tipus", "image/jpeg"));
                if (!v.optBoolean("siker")) hiba = v.optString("hiba");
            } catch (Api.NincsNet e) {
                hiba = "Nincs net: töltsd ki kézzel, a mentés megvárja a netet.";
            } catch (Exception e) { hiba = e.getMessage(); }
            final JSONObject r = v;
            final String h = hiba;
            runOnUiThread(() -> {
                allapotIr(h == null ? "" : h);
                if (r != null && r.optBoolean("siker")) {
                    JSONObject hb = r.optJSONObject("helyettesito");
                    if (hb != null) hbMutat(hb);
                    else kitolt(r);
                }
            });
        }).start();
    }

    // ---------------- Helyettesítő bizonylat ----------------

    /** A fotón a Könyvelés igazolásának kódja van: rövid ellenőrzés, aztán feltöltés a tételhez. */
    private void hbMutat(JSONObject h) {
        if (isFinishing()) return;
        if (!h.optString("hiba").isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Helyettesítő bizonylat").setMessage(h.optString("hiba"))
                    .setPositiveButton("Újrafotózom", (d, w) -> {
                        for (File f : oldalak) f.delete();
                        oldalak.clear();
                        olvasva = false;
                        kepsorRajzol();
                        fotoz();
                    })
                    .setNegativeButton("Mégse", null).show();
            return;
        }
        StringBuilder b = new StringBuilder();
        b.append(h.optString("azon")).append("\n").append(h.optString("haz"));
        if (!h.optString("mit").isEmpty()) b.append("\n").append(h.optString("mit"));
        if (!h.optString("osszeg").isEmpty()) b.append("\n").append(ezres(szam(h.optString("osszeg")))).append(" Ft");
        new AlertDialog.Builder(this).setTitle("Helyettesítő bizonylat").setMessage(b.toString())
                .setPositiveButton("Feltöltés", (d, w) -> hbFeltolt(h))
                .setNegativeButton("Mégse", null).setCancelable(false).show();
    }

    private void hbFeltolt(JSONObject h) {
        allapotIr("Feltöltés…");
        mentes.setEnabled(false);
        final List<File> lapok = new ArrayList<>(oldalak);
        new Thread(() -> {
            String uzenet;
            boolean kesz = false;
            JSONObject j = null;
            try {
                File pdf = new File(Szamlak.mappa(this), lid + ".pdf");
                try (java.io.FileOutputStream f = new java.io.FileOutputStream(pdf)) { f.write(SzamlaPdf.pdf(lapok)); }
                j = new JSONObject().put("lid", lid).put("hb", h.optString("kod")).put("haz", h.optString("haz"))
                        .put("szallito", "Helyettesítő biz. " + h.optString("azon")).put("osszeg", h.optString("osszeg"))
                        .put("pdf", pdf.getAbsolutePath()).put("hiba", "");
                Szamlak.kivesz(this, lid);
                Szamlak.hozzaad(this, j);
                for (File f : lapok) f.delete();
                try {
                    JSONObject v = Szamlak.kuld(this, j);
                    if (v.optBoolean("siker")) {
                        Szamlak.kivesz(this, lid);
                        kesz = true;
                        uzenet = v.optBoolean("mar") ? "Ez már fel volt töltve." : "Feltöltve: " + h.optString("haz") + " · " + h.optString("azon");
                    } else {
                        uzenet = v.optString("hiba", "Nem sikerült feltölteni.");
                        Szamlak.jelol(this, lid, uzenet, false);
                    }
                } catch (Api.NincsNet e) {
                    kesz = true;
                    uzenet = "Nincs net: amint lesz, feltöltöm.";
                    SzinkronJob.most(this);
                }
            } catch (Exception e) {
                uzenet = e.getMessage() == null ? "Nem sikerült feltölteni." : e.getMessage();
                if (j != null) Szamlak.jelol(this, lid, uzenet, false);
            }
            final String u = uzenet;
            final boolean k = kesz;
            runOnUiThread(() -> {
                if (k) { Toast.makeText(this, u, Toast.LENGTH_LONG).show(); finish(); return; }
                allapotIr(u); oldalak.clear(); kepsorRajzol(); frissit(); elakadtakMutat();
            });
        }).start();
    }

    /** Csak az üres mezőket tölti ki (amit Kira közben beírt, az marad). */
    private void kitolt(JSONObject r) {
        if (haz.isEmpty() && !r.optString("haz").isEmpty()) { haz = r.optString("haz"); hazGomb.setText(haz); }
        if (ures(szallito)) szallito.setText(r.optString("szallito"));
        if (ures(osszeg)) { osszeg.setText(r.optString("osszeg")); eredetiOsszeg = r.optString("osszeg"); }
        if (ures(sorszam)) sorszam.setText(r.optString("sorszam"));
        if (ures(datum)) datum.setText(r.optString("datum"));
        if (ures(gkod) && !r.optString("gkod").isEmpty()) {
            String k = r.optString("gkod");
            for (String x : gkodLista) if (x.startsWith(k + " ")) { k = x; break; }
            gkod.setText(k);
            gkod.dismissDropDown();
        }
        szallito.dismissDropDown();
        if (r.optBoolean("kp")) {
            kp.setChecked(true);
            if ("kesz".equals(r.optString("penz"))) keszpenz.performClick();
            else if ("kartya".equals(r.optString("penz"))) kartya.performClick();
        }
        frissit();
    }

    private void penztarKer(String h) {
        penztarHaz = h;
        penztar = null;
        new Thread(() -> {
            try {
                JSONObject v = Api.hiv(this, new JSONObject().put("muvelet", "telefon_penztar").put("haz", h));
                if (v.optBoolean("siker") && !v.isNull("egyenleg")) {
                    long e = Math.round(v.optDouble("egyenleg"));
                    runOnUiThread(() -> { if (h.equals(penztarHaz)) { penztar = e; frissit(); } });
                }
            } catch (Exception ignored) { }
        }).start();
    }

    private void ment(boolean kerdes) {
        String d = datum.getText().toString().trim();
        if (!d.matches("\\d{4}-\\d{2}-\\d{2}")) { allapotIr("A dátum nem jó."); return; }
        String g = gkod.getText().toString().trim();
        String kod = g.matches("(?i)G\\d+.*") ? g.split("\\s+")[0].toUpperCase(Locale.ROOT) : "";
        mentes.setEnabled(false);
        megkerdezem.setEnabled(false);
        allapotIr("Mentés…");
        final List<File> lapok = new ArrayList<>(oldalak);
        new Thread(() -> {
            String uzenet;
            boolean kesz = false, dupla = false;
            JSONObject j = null;
            try {
                File pdf = new File(Szamlak.mappa(this), lid + ".pdf");
                try (java.io.FileOutputStream f = new java.io.FileOutputStream(pdf)) { f.write(SzamlaPdf.pdf(lapok)); }
                j = new JSONObject().put("lid", lid).put("haz", haz).put("honap", d.substring(0, 7)).put("nap", d.substring(8, 10))
                        .put("szallito", szallito.getText().toString().trim()).put("osszeg", String.valueOf(szam(osszeg.getText().toString())))
                        .put("sorszam", sorszam.getText().toString().trim()).put("gkod", kod)
                        .put("kp", kp.isChecked()).put("megkerdezem", kerdes).put("pdf", pdf.getAbsolutePath()).put("hiba", "");
                Szamlak.kivesz(this, lid);
                Szamlak.hozzaad(this, j);
                for (File f : lapok) f.delete();
                try {
                    JSONObject v = Szamlak.kuld(this, j);
                    if (v.optBoolean("siker")) {
                        Szamlak.kivesz(this, lid);
                        kesz = true;
                        uzenet = "Elmentve: " + v.optString("nev") + ("hiba".equals(v.optString("kerdes")) ? "\nA kérdést nem tudtam a Könyvelésbe írni, írd be ott." : "ok".equals(v.optString("kerdes")) ? "\nBekerült a Kérdések közé." : "");
                    } else {
                        dupla = v.optBoolean("dupla");
                        uzenet = v.optString("hiba", "Nem sikerült menteni.");
                        Szamlak.jelol(this, lid, uzenet, dupla);
                    }
                } catch (Api.NincsNet e) {
                    kesz = true;
                    uzenet = "Nincs net: a számla megvárja, és amint lesz net, elmentem.";
                    SzinkronJob.most(this);
                }
            } catch (Exception e) {
                uzenet = e.getMessage() == null ? "Nem sikerült menteni." : e.getMessage();
                if (j != null) Szamlak.jelol(this, lid, uzenet, false);
            }
            final String u = uzenet;
            final boolean k = kesz, du = dupla;
            runOnUiThread(() -> {
                if (k) { Toast.makeText(this, u, Toast.LENGTH_LONG).show(); finish(); return; }
                if (du) duplaKerdes(u);
                else { allapotIr(u); oldalak.clear(); kepsorRajzol(); frissit(); elakadtakMutat(); }
            });
        }).start();
    }

    private void duplaKerdes(String uzenet) {
        new AlertDialog.Builder(this).setMessage(uzenet)
                .setPositiveButton("Mégis mentem", (d, w) -> { Szamlak.megisKuld(this, lid); SzinkronJob.most(this); Toast.makeText(this, "Mentem…", Toast.LENGTH_SHORT).show(); finish(); })
                .setNegativeButton("Nem mentem", (d, w) -> { Szamlak.kivesz(this, lid); finish(); })
                .setCancelable(false).show();
    }

    /** Ha egy korábbi (net nélkül mentett) számla elakadt, itt dönthet róla. */
    private void elakadtakMutat() {
        List<JSONObject> l = Szamlak.elakadtak(this);
        if (l.isEmpty() || isFinishing()) return;
        JSONObject j = l.get(0);
        if (j.optString("lid").equals(lid)) return;
        String cim = j.optString("haz") + " · " + j.optString("szallito") + " · " + j.optString("osszeg") + " Ft";
        new AlertDialog.Builder(this).setTitle("Nem mentett számla").setMessage(cim + "\n\n" + j.optString("hiba"))
                .setPositiveButton(j.optBoolean("dupla") ? "Mégis mentem" : "Újra", (d, w) -> { Szamlak.megisKuld(this, j.optString("lid")); SzinkronJob.most(this); })
                .setNegativeButton("Törlöm", (d, w) -> Szamlak.kivesz(this, j.optString("lid")))
                .setNeutralButton("Később", null).show();
    }

    /** G-kód lista: a beírt szöveg bárhol lehet a kódban vagy a névben (ékezet nélkül is). */
    private class SzuroAdapter extends ArrayAdapter<String> {
        private final List<String> minden;
        SzuroAdapter(List<String> l) { super(SzamlaActivity.this, android.R.layout.simple_dropdown_item_1line, new ArrayList<>(l)); minden = new ArrayList<>(l); }
        @Override public android.widget.Filter getFilter() {
            return new android.widget.Filter() {
                @Override protected FilterResults performFiltering(CharSequence q) {
                    String t = sima(q == null ? "" : q.toString());
                    List<String> ki = new ArrayList<>();
                    for (String x : minden) if (t.isEmpty() || sima(x).contains(t)) ki.add(x);
                    FilterResults r = new FilterResults();
                    r.values = ki;
                    r.count = ki.size();
                    return r;
                }
                @SuppressWarnings("unchecked")
                @Override protected void publishResults(CharSequence q, FilterResults r) {
                    clear();
                    if (r.values != null) addAll((List<String>) r.values);
                    notifyDataSetChanged();
                }
            };
        }
    }

    private static String sima(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
