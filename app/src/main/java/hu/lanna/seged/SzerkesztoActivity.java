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
    private String tipus = "";   // "hivas" / "email" / "" (Kira 2026-12-15)
    private String mentettSzoveg = "", mentettHaz = "", mentettTipus = "";
    private EditText iras;
    private TextView hazGomb, tipusGomb;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable kesleltetett = this::ment;
    private static final int KAMERA = 11, FOTO = 12;
    private int w;
    private LinearLayout kepsor;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Lap lap = new Lap(this, this::vissza);
        w = lap.w;

        ScrollView gorgeto = new ScrollView(this);
        gorgeto.setFillViewport(true);
        gorgeto.setVerticalScrollBarEnabled(false);
        gorgeto.setOverScrollMode(View.OVER_SCROLL_NEVER);
        iras = new VonalasIras(this, Math.max(2, Math.round(w * 0.002f)), Math.round(w * 0.012f),
                getResources().getFont(R.font.csempe_betu), Math.round(w * 0.05f));
        iras.setBackground(null);
        iras.setGravity(Gravity.TOP | Gravity.START);
        iras.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.042f);
        iras.setLineSpacing(w * 0.042f, 1f);
        iras.setTextColor(Lap.SOTET_SZOVEG);
        iras.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        iras.setSingleLine(false);
        iras.setPadding(0, Math.round(w * 0.03f), Math.round(w * 0.01f), Math.round(w * 0.03f));
        LinearLayout tart = new LinearLayout(this);
        tart.setOrientation(LinearLayout.VERTICAL);
        tart.addView(iras, new LinearLayout.LayoutParams(-1, 0, 1));
        // a jegyzet fotói nagyban, a lap teljes szélességében, a szöveg alatt (Kira 2026-12-14)
        kepsor = new LinearLayout(this);
        kepsor.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-1, -2);
        klp.bottomMargin = Math.round(w * 0.03f);
        tart.addView(kepsor, klp);
        gorgeto.addView(tart, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        lap.tartalom.addView(gorgeto, new android.widget.FrameLayout.LayoutParams(-1, -1));

        lap.sav.addView(lap.ikon(this, R.drawable.ikon_kuka, v -> torles()), lap.ikonHely());
        lap.sav.addView(lap.ikon(this, R.drawable.ikon_kamera, v -> kamera()), lap.ikonHely());
        tipusGomb = lap.kontur(this, "Típus", false);
        tipusGomb.setOnClickListener(v -> tipusValaszto());
        lap.sav.addView(tipusGomb, lap.gombHely(true));
        // A Ház gomb a maradék helyen, jobbra igazítva; hosszú háznévnél "…"-ra rövidül, a Mentés mindig kifér.
        android.widget.FrameLayout hazHely = new android.widget.FrameLayout(this);
        hazGomb = lap.kontur(this, "Ház", true);
        hazGomb.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hazGomb.setOnClickListener(v -> hazValaszto());
        hazHely.addView(hazGomb, new android.widget.FrameLayout.LayoutParams(-2, -1, Gravity.END));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, lap.gombMag(), 1);
        hlp.leftMargin = Math.round(w * 0.033f);
        lap.sav.addView(hazHely, hlp);
        TextView mentes = lap.sotet(this, "Mentés");
        mentes.setOnClickListener(v -> { h.removeCallbacks(kesleltetett); ment(); vissza(); });
        lap.sav.addView(mentes, lap.gombHely(true));
        setContentView(lap.gyoker);

        Intent i = getIntent();
        String l = i.getStringExtra("lid");
        if (l != null && Tar.jegyzet(this, l) != null) {
            JSONObject j = Tar.jegyzet(this, l);
            lid = l;
            haz = j.optString("haz");
            tipus = j.optString("tipus");
            mentettTipus = tipus;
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
        tipusFelirat();
        kepekRajzol();

        TextWatcher figyelo = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void afterTextChanged(Editable s) {
                h.removeCallbacks(kesleltetett);
                h.postDelayed(kesleltetett, 1200);
            }
        };
        iras.addTextChangedListener(figyelo);
    }

    /** Vissza a Jegyzetek főoldalára (widgetről indítva is oda, nem ki az appból). */
    private void vissza() {
        if (isTaskRoot()) startActivity(new Intent(this, JegyzetekActivity.class));
        finish();
    }

    @Override
    public void onBackPressed() { vissza(); }

    // ---------------- fotók ----------------

    private org.json.JSONArray fotok() {
        JSONObject j = lid == null ? null : Tar.jegyzet(this, lid);
        org.json.JSONArray a = j == null ? null : j.optJSONArray("fotok");
        return a == null ? new org.json.JSONArray() : a;
    }

    private void kamera() {
        startActivityForResult(new Intent(this, KameraActivity.class), KAMERA);
    }

    @Override
    protected void onActivityResult(int k, int r, Intent data) {
        super.onActivityResult(k, r, data);
        if (r != RESULT_OK || data == null) return;
        if (k == KAMERA) {
            java.util.ArrayList<String> uj = data.getStringArrayListExtra("fidek");
            if (uj == null || uj.isEmpty()) return;
            h.removeCallbacks(kesleltetett);
            ment();
            if (lid == null) lid = Tar.ujLid();
            org.json.JSONArray a = fotok();
            for (String f : uj) a.put(f);
            Tar.fotokMent(this, lid, a);
        } else if (k == FOTO) {
            String torolt = data.getStringExtra("torolt");
            if (torolt == null || lid == null) return;
            org.json.JSONArray a = fotok(), uj = new org.json.JSONArray();
            for (int i = 0; i < a.length(); i++) if (!torolt.equals(a.optString(i))) uj.put(a.optString(i));
            Tar.fotokMent(this, lid, uj);
            Fotok.fajl(this, torolt).delete();
        } else return;
        kepekRajzol();
        SzinkronJob.most(this);
        JegyzetWidget.frissit(this);
    }

    private void kepekRajzol() {
        kepsor.removeAllViews();
        org.json.JSONArray a = fotok();
        kepsor.setVisibility(a.length() == 0 ? View.GONE : View.VISIBLE);
        // fotó nélkül a szöveg kitölti a lapot; fotóval a szöveg (min. 3 sor) után jönnek a képek
        iras.setMinLines(a.length() == 0 ? 0 : 3);
        iras.setLayoutParams(a.length() == 0 ? new LinearLayout.LayoutParams(-1, 0, 1) : new LinearLayout.LayoutParams(-1, -2));
        int m = w;
        for (int i = 0; i < a.length(); i++) {
            String fid = a.optString(i);
            android.widget.ImageView k = new android.widget.ImageView(this);
            k.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            k.setAdjustViewBounds(true);
            k.setClipToOutline(true);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(w * 0.025f);
            g.setColor(0xFFD9CCE6);
            k.setBackground(g);
            android.graphics.Bitmap b = Fotok.kicsi(this, fid, m / 2);
            if (b != null) k.setImageBitmap(b);
            k.setOnClickListener(v -> {
                Intent n = new Intent(this, FotoActivity.class);
                n.putExtra("fid", fid);
                startActivityForResult(n, FOTO);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Math.round(w * 0.025f);
            kepsor.addView(k, lp);
        }
    }

    /** A jegyzet szövege; az első sora a cím. */
    private String teljes() {
        return iras.getText().toString();
    }

    private void hazFelirat() {
        hazGomb.setText(haz.isEmpty() ? "Ház" : haz);
    }

    private void ment() {
        String szoveg = teljes();
        if (szoveg.equals(mentettSzoveg) && haz.equals(mentettHaz) && tipus.equals(mentettTipus)) return;
        if (lid == null && szoveg.trim().isEmpty()) return;
        if (lid == null) lid = Tar.ujLid();
        Tar.helyiMentes(this, lid, szoveg, haz, tipus);
        mentettSzoveg = szoveg;
        mentettHaz = haz;
        mentettTipus = tipus;
        SzinkronJob.most(this);
        JegyzetWidget.frissit(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(kesleltetett);
        ment();
    }

    private void tipusFelirat() {
        tipusGomb.setText("hivas".equals(tipus) ? "📞" : "email".equals(tipus) ? "✉" : "Típus");
    }

    /** Miről szól a jegyzet: telefonhívásról, e-mailről, vagy egyikről sem. */
    private void tipusValaszto() {
        String[] nevek = {"📞  Hívás", "✉  E-mail", "Nincs"};
        String[] ertek = {"hivas", "email", ""};
        new AlertDialog.Builder(this).setItems(nevek, (d, i) -> {
            tipus = ertek[i];
            tipusFelirat();
            ment();
        }).show();
    }

    private void hazValaszto() {
        HazValaszto.mutat(this, h -> { haz = h; hazFelirat(); ment(); });
    }

    private void torles() {
        new AlertDialog.Builder(this).setMessage("Törlöd ezt a jegyzetet?")
                .setPositiveButton("Törlés", (d, w) -> {
                    h.removeCallbacks(kesleltetett);
                    if (lid != null) {
                        Tar.torol(this, lid);
                        SzinkronJob.most(this);
                        JegyzetWidget.frissit(this);
                    }
                    lid = null;
                    mentettSzoveg = teljes();
                    vissza();
                })
                .setNegativeButton("Mégse", null).show();
    }

    /**
     * Írómező vonalas papírként. Egyetlen mező (így az egész jegyzet egyben kijelölhető, másolható):
     * az első sor a cím, vastag betűvel, alatta bemélyedő elválasztó; a többi sor vonalakon ül.
     */
    private static final class VonalasIras extends EditText {
        private final android.graphics.Paint vonal = new android.graphics.Paint();
        private final android.graphics.Paint sotet = new android.graphics.Paint();
        private final android.graphics.Paint vilagos = new android.graphics.Paint();
        private final int vast, le;
        private final android.graphics.Typeface cimBetu;
        private final int cimMeret;
        private Object[] cimStilus = new Object[0];

        VonalasIras(android.content.Context c, int vast, int le, android.graphics.Typeface cimBetu, int cimMeret) {
            super(c);
            this.vast = vast;
            this.le = le;
            this.cimBetu = cimBetu;
            this.cimMeret = cimMeret;
            vonal.setColor(Lap.VONAL_SZIN);
            sotet.setColor(0xFFA894BC);
            vilagos.setColor(0xFFF4EEF8);
            addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
                @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
                @Override public void afterTextChanged(Editable e) { cimFormaz(e); }
            });
        }

        private int cimVege(CharSequence s) {
            int n = s.toString().indexOf('\n');
            return n < 0 ? s.length() : n;
        }

        private void cimFormaz(Editable e) {
            for (Object o : cimStilus) e.removeSpan(o);
            int v = cimVege(e);
            if (v == 0) { cimStilus = new Object[0]; return; }
            final android.graphics.Typeface tf = cimBetu;
            Object betu = new android.text.style.MetricAffectingSpan() {
                @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(tf); }
                @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(tf); }
            };
            Object meret = new android.text.style.AbsoluteSizeSpan(cimMeret);
            e.setSpan(betu, 0, v, android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            e.setSpan(meret, 0, v, android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            cimStilus = new Object[]{betu, meret};
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            android.text.Layout l = getLayout();
            if (l != null) {
                int fent = getExtendedPaddingTop();
                int cimUtolso = l.getLineForOffset(cimVege(getText()));
                // bemélyedő elválasztó a cím alatt
                int y = fent + l.getLineBottom(cimUtolso) - (int) (getLineSpacingExtra() * 0.45f);
                c.drawRect(0, y, getWidth(), y + vast, sotet);
                c.drawRect(0, y + vast, getWidth(), y + 2 * vast, vilagos);
                // vonalak a szöveg sorai alatt, aztán az üres részen tovább
                int koz = getLineHeight();
                int lent = (int) getPaint().descent() + le;
                int utolso = l.getLineCount() - 1;
                int sorY = 0;
                for (int i = cimUtolso + 1; i <= utolso; i++) {
                    sorY = fent + l.getLineBaseline(i) + lent;
                    c.drawRect(0, sorY, getWidth(), sorY + vast, vonal);
                }
                if (utolso <= cimUtolso) sorY = y + 2 * vast + koz - (int) (getLineSpacingExtra() * 0.55f);
                else sorY += koz;
                for (; sorY < getHeight(); sorY += koz) c.drawRect(0, sorY, getWidth(), sorY + vast, vonal);
            }
            super.onDraw(c);
        }
    }
}
