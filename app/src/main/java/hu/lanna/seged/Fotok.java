package hu.lanna.seged;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.UUID;

/**
 * Jegyzetfotók (Kira 2026-12-14). Egy fotó = egy kicsinyített JPEG a telefonon (files/fotok/F….jpg) és a
 * Drive-on (Hangjegyzetek\Jegyzetfotók\F….jpg). A jegyzet "fotok" listája ezeket az azonosítókat tartalmazza.
 * Net nélkül is működik: a még fel nem ment fotók azonosítója a "foto_fel" listában vár.
 */
final class Fotok {
    private Fotok() {}

    private static final LruCache<String, Bitmap> KICSIK = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    static File mappa(Context c) {
        File m = new File(c.getFilesDir(), "fotok");
        if (!m.exists()) m.mkdirs();
        return m;
    }

    static File fajl(Context c, String fid) { return new File(mappa(c), fid + ".jpg"); }

    static String ujFid() { return "F" + UUID.randomUUID().toString().replace("-", "").substring(0, 16); }

    /** Kép (kamera vagy galéria) beolvasása kicsinyítve; visszaadja az új fotó azonosítóját. */
    static String hozzaad(Context c, Uri u) throws Exception {
        String fid = ujFid();
        SzamlaPdf.kepMent(c.getContentResolver(), u, fajl(c, fid));
        varolista(c, fid, true);
        return fid;
    }

    // ---- feltöltésre váró fotók ----

    private static synchronized void varolista(Context c, String fid, boolean be) {
        try {
            JSONArray a = new JSONArray(Tar.p(c).getString("foto_fel", "[]"));
            JSONArray uj = new JSONArray();
            for (int i = 0; i < a.length(); i++) if (!fid.equals(a.optString(i))) uj.put(a.optString(i));
            if (be) uj.put(fid);
            Tar.p(c).edit().putString("foto_fel", uj.toString()).apply();
        } catch (Exception ignored) { }
    }

    private static synchronized JSONArray varok(Context c) {
        try { return new JSONArray(Tar.p(c).getString("foto_fel", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    /** A még fel nem ment fotók feltöltése. Nincs net: kivétel, a többi később. */
    static void felkuld(Context c) throws Exception {
        JSONArray a = varok(c);
        for (int i = 0; i < a.length(); i++) {
            String fid = a.optString(i);
            File f = fajl(c, fid);
            if (!f.exists()) { varolista(c, fid, false); continue; }
            String adat = Base64.encodeToString(SzamlaPdf.olvas(f), Base64.NO_WRAP);
            JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_foto_ment")
                    .put("muvelet_id", "foto-" + fid).put("fid", fid).put("adat", adat));
            if (v.optBoolean("siker")) varolista(c, fid, false);
        }
    }

    /** A jegyzetekben szereplő, de a telefonon még nem lévő fotók letöltése (pl. újratelepítés után). */
    static void letoltHianyzo(Context c) {
        JSONArray j = Tar.jegyzetek(c);
        for (int i = 0; i < j.length(); i++) {
            JSONArray f = j.optJSONObject(i).optJSONArray("fotok");
            for (int k = 0; f != null && k < f.length(); k++) {
                String fid = f.optString(k);
                if (fajl(c, fid).exists()) continue;
                try {
                    JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_foto").put("fid", fid));
                    if (!v.optBoolean("siker")) continue;
                    byte[] b = Base64.decode(v.optString("adat"), Base64.DEFAULT);
                    File ide = fajl(c, fid), tmp = new File(ide.getPath() + ".tmp");
                    try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(b); }
                    tmp.renameTo(ide);
                } catch (Exception e) {
                    return; // nincs net: majd legközelebb
                }
            }
        }
    }

    /** Kicsinyített kép a bélyegképekhez / cetlihez (a hosszabb oldal legalább 'meret' képpont). */
    static Bitmap kicsi(Context c, String fid, int meret) {
        String kulcs = fid + "@" + meret;
        Bitmap b = KICSIK.get(kulcs);
        if (b != null) return b;
        File f = fajl(c, fid);
        if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int minta = 1;
        while (Math.min(o.outWidth, o.outHeight) / (minta * 2) >= meret) minta *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = minta;
        b = BitmapFactory.decodeFile(f.getPath(), o2);
        if (b != null) KICSIK.put(kulcs, b);
        return b;
    }
}
