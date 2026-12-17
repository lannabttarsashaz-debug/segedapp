package hu.lanna.seged;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

/**
 * Reggeli lap (Kira 2026-12-17): nagy betűkkel a hónap betűvel és a nap számmal ("december 17."),
 * alatta a hét napja. Évszám nincs. Koppintásra eltűnik. Később ide jönnek a saját naptár mai feladatai.
 */
public class ReggelActivity extends Activity {
    private static final String[] HONAP = {"január", "február", "március", "április", "május", "június", "július",
            "augusztus", "szeptember", "október", "november", "december"};
    private static final String[] NAP = {"vasárnap", "hétfő", "kedd", "szerda", "csütörtök", "péntek", "szombat"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF10042A);
        getWindow().setNavigationBarColor(0xFF0E0322);
        int w = getResources().getDisplayMetrics().widthPixels;
        Calendar c = Calendar.getInstance();

        FrameLayout gyoker = new FrameLayout(this);
        ImageView hat = new ImageView(this);
        hat.setImageResource(R.drawable.fo_hatter);
        hat.setScaleType(ImageView.ScaleType.CENTER_CROP);
        gyoker.addView(hat, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        Typeface cim = getResources().getFont(R.font.cim_betu);
        TextView datum = new TextView(this);
        datum.setText(HONAP[c.get(Calendar.MONTH)] + " " + c.get(Calendar.DAY_OF_MONTH) + ".");
        datum.setTypeface(cim);
        datum.setTextColor(0xFFF1EAF8);
        datum.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.15f);
        datum.setGravity(Gravity.CENTER);
        datum.setShadowLayer(w * 0.01f, 0, w * 0.004f, 0x99000000);
        t.addView(datum);
        TextView nap = new TextView(this);
        nap.setText(NAP[c.get(Calendar.DAY_OF_WEEK) - 1]);
        nap.setTypeface(cim);
        nap.setTextColor(0xFFCBB8E6);
        nap.setTextSize(TypedValue.COMPLEX_UNIT_PX, w * 0.09f);
        nap.setGravity(Gravity.CENTER);
        nap.setShadowLayer(w * 0.01f, 0, w * 0.004f, 0x99000000);
        t.addView(nap);
        gyoker.addView(t, new FrameLayout.LayoutParams(-1, -1));

        gyoker.setOnClickListener(v -> finish());
        setContentView(gyoker);
    }
}
