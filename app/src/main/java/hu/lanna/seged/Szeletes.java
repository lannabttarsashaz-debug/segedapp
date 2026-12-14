package hu.lanna.seged;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Kép három szeletben: a teteje és az alja arányosan, a közepe nyúlik (bármilyen magasra kitölti a helyet). */
final class Szeletes extends Drawable {
    private final Bitmap kep;
    private final int fent, lent; // képpontban: e kettő között nyúlik
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

    Szeletes(Context c, int res, int fent, int lent) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        kep = BitmapFactory.decodeResource(c.getResources(), res, o);
        this.fent = fent;
        this.lent = lent;
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float s = b.width() / (float) kep.getWidth();
        int f = Math.round(fent * s);
        int l = Math.round((kep.getHeight() - lent) * s);
        int k = Math.max(0, b.height() - f - l);
        c.drawBitmap(kep, new Rect(0, 0, kep.getWidth(), fent), new Rect(b.left, b.top, b.right, b.top + f), p);
        c.drawBitmap(kep, new Rect(0, fent, kep.getWidth(), lent), new Rect(b.left, b.top + f, b.right, b.top + f + k), p);
        c.drawBitmap(kep, new Rect(0, lent, kep.getWidth(), kep.getHeight()), new Rect(b.left, b.top + f + k, b.right, b.top + f + k + l), p);
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
