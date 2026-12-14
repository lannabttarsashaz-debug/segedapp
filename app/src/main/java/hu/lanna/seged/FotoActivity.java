package hu.lanna.seged;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Egy jegyzetfotó teljes képernyőn: két ujjal nagyítható, húzható, dupla koppintás = vissza az egészre; kuka = törlés. */
public class FotoActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        int w = getResources().getDisplayMetrics().widthPixels;
        String fid = getIntent().getStringExtra("fid");

        FrameLayout gyoker = new FrameLayout(this);
        gyoker.setBackgroundColor(0xFF000000);
        Bitmap kep = fid == null ? null : BitmapFactory.decodeFile(Fotok.fajl(this, fid).getPath());
        if (kep == null) { finish(); return; }
        gyoker.addView(new Nagyito(this, kep), new FrameLayout.LayoutParams(-1, -1));

        ImageView kuka = new ImageView(this);
        kuka.setImageResource(R.drawable.ikon_kuka_feher);
        int p = Math.round(w * 0.035f);
        kuka.setPadding(p, p, p, p);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(0x99261638);
        kuka.setBackground(g);
        int d = Math.round(w * 0.15f);
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(d, d, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        klp.bottomMargin = Math.round(w * 0.08f);
        gyoker.addView(kuka, klp);
        kuka.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("Törlöd ezt a fotót?")
                .setPositiveButton("Törlés", (x, y) -> {
                    setResult(RESULT_OK, new Intent().putExtra("torolt", fid));
                    finish();
                })
                .setNegativeButton("Mégse", null).show());
        setContentView(gyoker);
    }

    /** Nagyítható kép. */
    private static final class Nagyito extends View {
        private final Bitmap kep;
        private final Matrix m = new Matrix();
        private float alap = 1f, nagyitas = 1f;
        private final ScaleGestureDetector csip;
        private final GestureDetector mozdulat;

        Nagyito(Context c, Bitmap kep) {
            super(c);
            this.kep = kep;
            csip = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    float uj = Math.max(1f, Math.min(6f, nagyitas * d.getScaleFactor()));
                    float f = uj / nagyitas;
                    nagyitas = uj;
                    m.postScale(f, f, d.getFocusX(), d.getFocusY());
                    hatar();
                    invalidate();
                    return true;
                }
            });
            mozdulat = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                    if (nagyitas <= 1f) return false;
                    m.postTranslate(-dx, -dy);
                    hatar();
                    invalidate();
                    return true;
                }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (nagyitas > 1f) illeszt();
                    else { nagyitas = 2.5f; m.postScale(2.5f, 2.5f, e.getX(), e.getY()); hatar(); }
                    invalidate();
                    return true;
                }
            });
        }

        @Override protected void onSizeChanged(int a, int b, int c, int d) { illeszt(); }

        private void illeszt() {
            if (getWidth() == 0) return;
            alap = Math.min((float) getWidth() / kep.getWidth(), (float) getHeight() / kep.getHeight());
            nagyitas = 1f;
            m.reset();
            m.postScale(alap, alap);
            m.postTranslate((getWidth() - kep.getWidth() * alap) / 2f, (getHeight() - kep.getHeight() * alap) / 2f);
        }

        /** A kép ne csússzon le a képernyőről (ha kisebb, középen marad). */
        private void hatar() {
            float[] v = new float[9];
            m.getValues(v);
            float sz = kep.getWidth() * v[Matrix.MSCALE_X], ma = kep.getHeight() * v[Matrix.MSCALE_Y];
            float x = v[Matrix.MTRANS_X], y = v[Matrix.MTRANS_Y], dx = 0, dy = 0;
            if (sz <= getWidth()) dx = (getWidth() - sz) / 2f - x;
            else if (x > 0) dx = -x;
            else if (x + sz < getWidth()) dx = getWidth() - (x + sz);
            if (ma <= getHeight()) dy = (getHeight() - ma) / 2f - y;
            else if (y > 0) dy = -y;
            else if (y + ma < getHeight()) dy = getHeight() - (y + ma);
            m.postTranslate(dx, dy);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            csip.onTouchEvent(e);
            mozdulat.onTouchEvent(e);
            return true;
        }

        @Override protected void onDraw(Canvas c) { c.drawBitmap(kep, m, null); }
    }
}
