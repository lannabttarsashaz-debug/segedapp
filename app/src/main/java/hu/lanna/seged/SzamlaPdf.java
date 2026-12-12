package hu.lanna.seged;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Fotó → számla-PDF. A fotót a telefon kicsinyíti (hosszabb oldal 1600 pont, kb. 150–190 dpi egy A4-en, JPEG 75-ös
 * minőség: olvasható, és kicsi marad), az oldalakból egy egyszerű, képes PDF lesz (mint egy szkennelt számla).
 */
final class SzamlaPdf {
    private SzamlaPdf() {}

    static final int HOSSZ = 1600;

    /** Egy fotó beolvasása (forgatás a fotó adatai szerint), kicsinyítve, JPEG-ként a megadott fájlba. */
    static void kepMent(ContentResolver cr, Uri u, File ki) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream be = cr.openInputStream(u)) { BitmapFactory.decodeStream(be, null, o); }
        if (o.outWidth <= 0 || o.outHeight <= 0) throw new IOException("A képet nem tudom megnyitni.");
        int minta = 1;
        while (Math.max(o.outWidth, o.outHeight) / (minta * 2) >= HOSSZ) minta *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = minta;
        Bitmap b;
        try (InputStream be = cr.openInputStream(u)) { b = BitmapFactory.decodeStream(be, null, o2); }
        if (b == null) throw new IOException("A képet nem tudom megnyitni.");
        int fok = 0;
        try (InputStream be = cr.openInputStream(u)) {
            int ir = new ExifInterface(be).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            fok = ir == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : ir == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : ir == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception ignored) { }
        float arany = Math.min(1f, (float) HOSSZ / Math.max(b.getWidth(), b.getHeight()));
        Matrix m = new Matrix();
        m.postScale(arany, arany);
        if (fok != 0) m.postRotate(fok);
        Bitmap kesz = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        try (FileOutputStream f = new FileOutputStream(ki)) { kesz.compress(Bitmap.CompressFormat.JPEG, 75, f); }
        if (kesz != b) kesz.recycle();
        b.recycle();
    }

    static byte[] olvas(File f) throws IOException {
        try (InputStream be = new java.io.FileInputStream(f)) {
            ByteArrayOutputStream ki = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = be.read(buf)) > 0) ki.write(buf, 0, n);
            return ki.toByteArray();
        }
    }

    /** A JPEG oldalakból PDF (oldalanként egy kép, a lap szélessége 595 pont = A4). */
    static byte[] pdf(List<File> oldalak) throws IOException {
        ByteArrayOutputStream ki = new ByteArrayOutputStream();
        List<Integer> hely = new ArrayList<>();
        int n = oldalak.size();
        // 1 = katalógus, 2 = lapok, utána oldalanként 3: lap, tartalom, kép
        ir(ki, "%PDF-1.4\n%âãÏÓ\n");
        hely.add(ki.size());
        ir(ki, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < n; i++) kids.append(3 + i * 3).append(" 0 R ");
        hely.add(ki.size());
        ir(ki, "2 0 obj\n<< /Type /Pages /Kids [" + kids + "] /Count " + n + " >>\nendobj\n");
        for (int i = 0; i < n; i++) {
            byte[] jpg = olvas(oldalak.get(i));
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(jpg, 0, jpg.length, o);
            int w = Math.max(1, o.outWidth), h = Math.max(1, o.outHeight);
            int lw = 595, lh = Math.round(595f * h / w);
            int lap = 3 + i * 3, tart = lap + 1, kep = lap + 2;
            hely.add(ki.size());
            ir(ki, lap + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + lw + " " + lh + "] /Resources << /XObject << /K" + i + " " + kep + " 0 R >> >> /Contents " + tart + " 0 R >>\nendobj\n");
            String rajz = "q " + lw + " 0 0 " + lh + " 0 0 cm /K" + i + " Do Q";
            hely.add(ki.size());
            ir(ki, tart + " 0 obj\n<< /Length " + rajz.length() + " >>\nstream\n" + rajz + "\nendstream\nendobj\n");
            hely.add(ki.size());
            ir(ki, kep + " 0 obj\n<< /Type /XObject /Subtype /Image /Width " + w + " /Height " + h + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + jpg.length + " >>\nstream\n");
            ki.write(jpg);
            ir(ki, "\nendstream\nendobj\n");
        }
        int xref = ki.size();
        StringBuilder x = new StringBuilder("xref\n0 " + (hely.size() + 1) + "\n0000000000 65535 f \n");
        for (int h : hely) x.append(String.format(java.util.Locale.ROOT, "%010d 00000 n \n", h));
        x.append("trailer\n<< /Size ").append(hely.size() + 1).append(" /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
        ir(ki, x.toString());
        return ki.toByteArray();
    }

    private static void ir(ByteArrayOutputStream ki, String s) throws IOException {
        ki.write(s.getBytes(StandardCharsets.ISO_8859_1));
    }
}
