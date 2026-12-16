package hu.lanna.seged;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Tulajdonosi megjegyzések (Kira 2026-12-16): albetétenként több külön megjegyzés (egy téma = egy megjegyzés),
 * mindegyik saját dátummal. Nem jegyzetek. A szerveren a „Telefonos jegyzetek” táblázat saját fülén vannak.
 * Mentéskor azonnal a telefonon is megvannak; ha nincs net, a következő frissítéskor mennek fel.
 * Fájl: {"m": {id: {id,haz,alb,szoveg,letrehozva,modositva}}, "var": {id: {id,haz,alb,nev,szoveg,torol,v}}}
 */
final class TulMegj {
    private TulMegj() {}

    private static File fajl(Context c) { return new File(c.getFilesDir(), "tul_megj2.json"); }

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
            File tmp = new File(c.getFilesDir(), "tul_megj2.tmp");
            try (FileOutputStream f = new FileOutputStream(tmp)) { f.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            tmp.renameTo(fajl(c));
        } catch (Exception ignored) { }
    }

    /** Egy lakás megjegyzései, a legújabb elöl. */
    static List<JSONObject> lista(Context c, String haz, String alb) {
        List<JSONObject> l = new ArrayList<>();
        if (haz == null || alb == null || alb.isEmpty()) return l;
        JSONObject m = olvas(c).optJSONObject("m");
        for (Iterator<String> it = m.keys(); it.hasNext(); ) {
            JSONObject x = m.optJSONObject(it.next());
            if (x != null && haz.equals(x.optString("haz")) && alb.equals(x.optString("alb"))) l.add(x);
        }
        l.sort((a, b) -> a.optBoolean("rogzitve") != b.optBoolean("rogzitve") ? (a.optBoolean("rogzitve") ? -1 : 1)
                : b.optString("letrehozva").compareTo(a.optString("letrehozva"))); // rögzítettek mindig felül
        return l;
    }

    static boolean van(Context c, String haz, String alb) { return !lista(c, haz, alb).isEmpty(); }

    /** "2026-12-16 10:58:29" -> "2026.12.16." (évekig megmaradnak, ezért évvel) */
    static String datum(String s) {
        return s == null || s.length() < 10 ? (s == null ? "" : s) : s.substring(0, 4) + "." + s.substring(5, 7) + "." + s.substring(8, 10) + ".";
    }

    static String ujId() { return "M-" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 12); }

    private static String most() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date());
    }

    /** Új vagy módosított megjegyzés (id = ujId() az újnál); üres szöveg = törlés. A rögzítés marad, ami volt. */
    static synchronized void ment(Context c, String id, String haz, String alb, String nev, String szoveg) {
        JSONObject x = olvas(c).optJSONObject("m").optJSONObject(id);
        ment(c, id, haz, alb, nev, szoveg, x != null && x.optBoolean("rogzitve"));
    }

    /** Rögzítés / levétel (Kira 2026-12-16): a rögzített megjegyzések mindig felül vannak. */
    static void rogzit(Context c, JSONObject x, boolean r) {
        ment(c, x.optString("id"), x.optString("haz"), x.optString("alb"), "", x.optString("szoveg"), r);
    }

    private static synchronized void ment(Context c, String id, String haz, String alb, String nev, String szoveg, boolean rogzitve) {
        try {
            JSONObject o = olvas(c);
            String sz = szoveg == null ? "" : szoveg.trim();
            JSONObject m = o.optJSONObject("m");
            if (sz.isEmpty()) m.remove(id);
            else {
                JSONObject x = m.optJSONObject(id);
                String t = most();
                if (x == null) x = new JSONObject().put("id", id).put("haz", haz).put("alb", alb).put("letrehozva", t);
                m.put(id, x.put("szoveg", sz).put("modositva", t).put("rogzitve", rogzitve));
            }
            o.optJSONObject("var").put(id, new JSONObject().put("id", id).put("haz", haz).put("alb", alb).put("nev", nev == null ? "" : nev)
                    .put("szoveg", sz).put("rogzitve", rogzitve).put("torol", sz.isEmpty()).put("v", System.currentTimeMillis()));
            ir(c, o);
        } catch (Exception ignored) { }
    }

    static void torol(Context c, JSONObject x) { ment(c, x.optString("id"), x.optString("haz"), x.optString("alb"), "", ""); }

    /** A várakozó mentések feltöltése, majd a friss lista letöltése. true, ha a telefonon változott valami. */
    static boolean frissit(Context c) throws Exception {
        JSONObject var = olvas(c).optJSONObject("var");
        for (Iterator<String> it = var.keys(); it.hasNext(); ) {
            String id = it.next();
            JSONObject x = var.optJSONObject(id);
            if (x == null) continue;
            JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_tul_megjegyzes_ment")
                    .put("muvelet_id", "tm-" + id + "-" + x.optLong("v")).put("id", id)
                    .put("haz", x.optString("haz")).put("alb", x.optString("alb")).put("nev", x.optString("nev"))
                    .put("szoveg", x.optString("szoveg")).put("rogzitve", x.optBoolean("rogzitve")).put("torol", x.optBoolean("torol")));
            if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
            synchronized (TulMegj.class) {
                JSONObject o = olvas(c);
                JSONObject mv = o.optJSONObject("var").optJSONObject(id);
                if (mv != null && mv.optLong("v") == x.optLong("v")) { o.optJSONObject("var").remove(id); ir(c, o); }
            }
        }
        JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_tul_megjegyzesek"));
        if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
        JSONArray l = v.optJSONArray("megjegyzesek");
        synchronized (TulMegj.class) {
            JSONObject o = olvas(c);
            JSONObject regi = o.optJSONObject("m");
            JSONObject m = new JSONObject();
            for (int i = 0; l != null && i < l.length(); i++) {
                JSONObject x = l.optJSONObject(i);
                if (x != null && !x.optString("id").isEmpty()) m.put(x.optString("id"), x);
            }
            JSONObject vv = o.optJSONObject("var");
            for (Iterator<String> it = vv.keys(); it.hasNext(); ) { // még fel nem ment helyi változás az erősebb
                String id = it.next();
                JSONObject x = vv.optJSONObject(id);
                if (x.optBoolean("torol")) m.remove(id);
                else if (regi.has(id)) m.put(id, regi.optJSONObject(id));
            }
            boolean valt = !m.toString().equals(regi.toString());
            o.put("m", m);
            ir(c, o);
            return valt;
        }
    }
}
