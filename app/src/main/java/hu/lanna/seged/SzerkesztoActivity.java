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
    private String mentettSzoveg = "", mentettHaz = "";
    private EditText iras, cimMezo;
    private TextView hazGomb;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable kesleltetett = this::ment;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Lap lap = new Lap(this, this::finish);
        int w = lap.w;

        ScrollView gorgeto = new ScrollView(this);
        gorgeto.setFillViewport(true);
        gorgeto.setVerticalScrollBarEnabled(false);
        gorgeto.setOverScrollMode(View.OVER_SCROLL_NEVER);
        iras = new VonalasIras(this, Math.max(2, Math.round(w * 0.002f)), Math.round(w * 0.012f));
        iras.setBackground(null);
        iras.setGravity(Gravity.TOP | Gravity.START);
        iras.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.042f);
        iras.setLineSpacing(w * 0.042f, 1f);
        iras.setTextColor(Lap.SOTET_SZOVEG);
        iras.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        iras.setSingleLine(false);
        iras.setPadding(0, Math.round(w * 0.03f), Math.round(w * 0.01f), Math.round(w * 0.03f));
        gorgeto.addView(iras, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Cím: vastag betű a lap tetején, alatta bemélyedő elválasztó (mint a lap alsó sávja fölött)
        cimMezo = new EditText(this);
        cimMezo.setBackground(null);
        cimMezo.setTypeface(getResources().getFont(R.font.csempe_betu));
        cimMezo.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.05f);
        cimMezo.setTextColor(Lap.SOTET_SZOVEG);
        cimMezo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        cimMezo.setHorizontallyScrolling(false);
        cimMezo.setMaxLines(3);
        cimMezo.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        cimMezo.setOnEditorActionListener((v, akcio, e) -> { iras.requestFocus(); return true; });
        cimMezo.setPadding(0, Math.round(w * 0.02f), Math.round(w * 0.01f), Math.round(w * 0.025f));

        LinearLayout oszlop = new LinearLayout(this);
        oszlop.setOrientation(LinearLayout.VERTICAL);
        oszlop.addView(cimMezo, new LinearLayout.LayoutParams(-1, -2));
        View sotetVonal = new View(this);
        sotetVonal.setBackgroundColor(0xFFA894BC);
        oszlop.addView(sotetVonal, new LinearLayout.LayoutParams(-1, Math.max(2, Math.round(w * 0.0022f))));
        View vilagosVonal = new View(this);
        vilagosVonal.setBackgroundColor(0xFFF4EEF8);
        oszlop.addView(vilagosVonal, new LinearLayout.LayoutParams(-1, Math.max(2, Math.round(w * 0.0022f))));
        oszlop.addView(gorgeto, new LinearLayout.LayoutParams(-1, 0, 1));
        lap.tartalom.addView(oszlop, new android.widget.FrameLayout.LayoutParams(-1, -1));

        lap.sav.addView(lap.ikon(this, R.drawable.ikon_kuka, v -> torles()), lap.ikonHely());
        lap.sav.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        hazGomb = lap.kontur(this, "Ház", true);
        hazGomb.setMaxWidth(Math.round(w * 0.42f));
        hazGomb.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hazGomb.setOnClickListener(v -> hazValaszto());
        lap.sav.addView(hazGomb, lap.gombHely(true));
        TextView mentes = lap.sotet(this, "Mentés");
        mentes.setOnClickListener(v -> { h.removeCallbacks(kesleltetett); ment(); finish(); });
        lap.sav.addView(mentes, lap.gombHely(true));
        setContentView(lap.gyoker);

        Intent i = getIntent();
        String l = i.getStringExtra("lid");
        if (l != null && Tar.jegyzet(this, l) != null) {
            JSONObject j = Tar.jegyzet(this, l);
            lid = l;
            haz = j.optString("haz");
            mentettSzoveg = j.optString("szoveg");
            mentettHaz = haz;
            int n = mentettSzoveg.indexOf('\n');
            cimMezo.setText(n < 0 ? mentettSzoveg : mentettSzoveg.substring(0, n));
            iras.setText(n < 0 ? "" : mentettSzoveg.substring(n + 1));
            mentettSzoveg = teljes();
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            String targy = i.getStringExtra(Intent.EXTRA_SUBJECT);
            String sz = i.getStringExtra(Intent.EXTRA_TEXT);
            cimMezo.setText(targy == null ? "" : targy.trim());
            iras.setText(sz == null ? "" : sz.trim());
            ment();
        }
        if (lid == null) {
            cimMezo.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        hazFelirat();

        TextWatcher figyelo = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void afterTextChanged(Editable s) {
                h.removeCallbacks(kesleltetett);
                h.postDelayed(kesleltetett, 1200);
            }
        };
        iras.addTextChangedListener(figyelo);
        cimMezo.addTextChangedListener(figyelo);
    }

    /** A jegyzet szövege: első sor a cím (lehet üres), utána a jegyzet. */
    private String teljes() {
        String c = cimMezo.getText().toString().replace('\n', ' ').trim();
        String t = iras.getText().toString();
        if (t.trim().isEmpty()) return c;
        return c + "\n" + t;
    }

    private void hazFelirat() {
        hazGomb.setText(haz.isEmpty() ? "Ház" : haz);
    }

    private void ment() {
        String szoveg = teljes();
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
                    finish();
                })
                .setNegativeButton("Mégse", null).show();
    }

    /** Írómező vonalas papírként: minden sor egy vonalon ül, az üres részen is folytatódnak a vonalak. */
    private static final class VonalasIras extends EditText {
        private final android.graphics.Paint p = new android.graphics.Paint();
        private final android.graphics.Rect r = new android.graphics.Rect();
        private final int vast, le;

        VonalasIras(android.content.Context c, int vast, int le) {
            super(c);
            this.vast = vast;
            this.le = le;
            p.setColor(Lap.VONAL_SZIN);
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            int koz = getLineHeight();
            int alap = getLineBounds(0, r) + le + (int) getPaint().descent();
            int sorok = Math.max(getLineCount(), (getHeight() - getPaddingTop()) / koz + 1);
            for (int i = 0; i < sorok; i++) {
                int y = alap + i * koz;
                c.drawRect(0, y, getWidth(), y + vast, p);
            }
            super.onDraw(c);
        }
    }
}
