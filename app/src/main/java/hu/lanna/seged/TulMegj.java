package hu.lanna.seged;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/**
 * Tulajdonosi megjegyzés (Kira 2026-12-16): albetétenként egy szöveg, a Tulajdonosi adatok kártyáján írható,
 * a hívókártya legfelül mutatja. Nem jegyzet. A szerveren a „Telefonos jegyzetek” táblázat saját fülén van.
 * Mentéskor azonnal a telefonon is megvan; ha nincs net, a következő frissítéskor megy fel.
 */
final class TulMegj {
    private TulMegj() {}

    private static File fajl(Context c) { return new File(c.getFilesDir(), "tul_megj.json"); }

    static String kulcs(String haz, String alb) { return haz + "|" + alb; }

    private static synchronized JSONObject olvas(Context c) {
        try {
            JSONObject o = new JSONObject(new String(SzamlaPdf.olvas(fajl(c)), StandardCharsets.UTF_8));
            if (!o.has("m")) o.put("m", new JSONObject());
            if (!o.has("var")) o.put("var", new JSONObject());
            return o;
        } catch (Exception e) {
            try { return new JSONObject().put("m", new JSONObject()).put("var", new JSONObject()); } catch (Exception x) { return new JSONObject(); }
        }
    }

    private static synchronized void ir(Context c, JSONObject o) {
        try {
            File tmp = new File(c.getFilesDir(), "tul_megj.tmp");
            try (FileOutputStream f = new FileOutputStream(tmp)) { f.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            tmp.renameTo(fajl(c));
        } catch (Exception ignored) { }
    }

    static String szoveg(Context c, String haz, String alb) {
        if (haz == null || alb == null || alb.isEmpty()) return "";
        return olvas(c).optJSONObject("m").optString(kulcs(haz, alb), "");
    }

    static boolean van(Context c, String haz, String alb) { return !szoveg(c, haz, alb).trim().isEmpty(); }

    /** Mentés a telefonon + feltöltésre vár. */
    static synchronized void ment(Context c, String haz, String alb, String nev, String szoveg) {
        try {
            JSONObject o = olvas(c);
            String k = kulcs(haz, alb);
            String sz = szoveg == null ? "" : szoveg.trim();
            if (sz.isEmpty()) o.optJSONObject("m").remove(k); else o.optJSONObject("m").put(k, sz);
            o.optJSONObject("var").put(k, new JSONObject().put("haz", haz).put("alb", alb).put("nev", nev == null ? "" : nev)
                    .put("szoveg", sz).put("v", System.currentTimeMillis()));
            ir(c, o);
        } catch (Exception ignored) { }
    }

    /** A várakozó mentések feltöltése, majd a friss lista letöltése. true, ha a telefonon változott valami. */
    static boolean frissit(Context c) throws Exception {
        JSONObject o = olvas(c);
        JSONObject var = o.optJSONObject("var");
        for (Iterator<String> it = var.keys(); it.hasNext(); ) {
            String k = it.next();
            JSONObject x = var.optJSONObject(k);
            if (x == null) continue;
            JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_tul_megjegyzes_ment")
                    .put("muvelet_id", "tm-" + Integer.toHexString(k.hashCode()) + "-" + x.optLong("v"))
                    .put("haz", x.optString("haz")).put("alb", x.optString("alb")).put("nev", x.optString("nev"))
                    .put("szoveg", x.optString("szoveg")));
            if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
            synchronized (TulMegj.class) {
                JSONObject most = olvas(c);
                JSONObject mv = most.optJSONObject("var").optJSONObject(k);
                if (mv != null && mv.optLong("v") == x.optLong("v")) { most.optJSONObject("var").remove(k); ir(c, most); }
            }
        }
        JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_tul_megjegyzesek"));
        if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
        JSONArray l = v.optJSONArray("megjegyzesek");
        synchronized (TulMegj.class) {
            JSONObject most = olvas(c);
            JSONObject m = new JSONObject();
            for (int i = 0; l != null && i < l.length(); i++) {
                JSONObject x = l.optJSONObject(i);
                if (x != null && !x.optString("szoveg").trim().isEmpty()) m.put(kulcs(x.optString("haz"), x.optString("alb")), x.optString("szoveg"));
            }
            JSONObject vv = most.optJSONObject("var");
            for (Iterator<String> it = vv.keys(); it.hasNext(); ) { // még fel nem ment helyi változás az erősebb
                String k = it.next();
                String sz = vv.optJSONObject(k).optString("szoveg");
                if (sz.isEmpty()) m.remove(k); else m.put(k, sz);
            }
            boolean valt = !m.toString().equals(most.optJSONObject("m").toString());
            most.put("m", m);
            ir(c, most);
            return valt;
        }
    }
}
