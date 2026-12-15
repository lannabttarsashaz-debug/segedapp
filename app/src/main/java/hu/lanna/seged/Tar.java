package hu.lanna.seged;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A telefonon tárolt adatok: a jegyzetek másolata (net nélkül is olvasható, írható) és a házlista.
 * Jegyzet: {lid, id, szoveg, haz, modositva, piszkos, verzio, torolt}
 *   lid = helyi azonosító, id = a szerver azonosítója (üres, amíg fel nem ment),
 *   piszkos = a telefonon változott, még nincs a szerveren.
 */
final class Tar {
    private Tar() {}

    static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("seged", Context.MODE_PRIVATE);
    }

    static synchronized JSONArray jegyzetek(Context c) {
        try {
            return new JSONArray(p(c).getString("jegyzetek", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static synchronized void ment(Context c, JSONArray a) {
        p(c).edit().putString("jegyzetek", a.toString()).apply();
    }

    static synchronized JSONObject jegyzet(Context c, String lid) {
        JSONArray a = jegyzetek(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j != null && lid.equals(j.optString("lid"))) return j;
        }
        return null;
    }

    static String ujLid() {
        return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    }

    static String most() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
    }

    /** A telefonon írt változás: azonnal elmenti, és megjelöli feltöltésre. */
    static synchronized void helyiMentes(Context c, String lid, String szoveg, String haz, String tipus) {
        JSONArray a = jegyzetek(c);
        JSONObject j = null;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && lid.equals(x.optString("lid"))) { j = x; break; }
        }
        try {
            if (j == null) {
                j = new JSONObject().put("lid", lid).put("id", "").put("verzio", 0);
                a.put(j);
            }
            j.put("szoveg", szoveg).put("haz", haz == null ? "" : haz).put("tipus", tipus == null ? "" : tipus).put("modositva", most())
                    .put("piszkos", true).put("verzio", j.optInt("verzio") + 1).remove("hiba");
        } catch (Exception ignored) { }
        ment(c, a);
    }

    /** A jegyzet fotóinak listája (új fotó vagy törlés); ha a jegyzet még nem létezik, létrejön. */
    static synchronized void fotokMent(Context c, String lid, JSONArray fotok) {
        JSONArray a = jegyzetek(c);
        JSONObject j = null;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && lid.equals(x.optString("lid"))) { j = x; break; }
        }
        try {
            if (j == null) {
                j = new JSONObject().put("lid", lid).put("id", "").put("verzio", 0).put("szoveg", "").put("haz", "");
                a.put(j);
            }
            j.put("fotok", fotok).put("modositva", most()).put("piszkos", true).put("verzio", j.optInt("verzio") + 1).remove("hiba");
        } catch (Exception ignored) { }
        ment(c, a);
    }

    static synchronized void torol(Context c, String lid) {
        JSONArray a = jegyzetek(c);
        JSONArray uj = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            if (lid.equals(x.optString("lid"))) {
                if (x.optString("id").isEmpty()) continue; // még fel sem ment: egyszerűen eltűnik
                try { x.put("torolt", true).put("piszkos", true); } catch (Exception ignored) { }
            }
            uj.put(x);
        }
        ment(c, uj);
    }

    /** Látható jegyzetek, a legutóbb módosított elöl. */
    static List<JSONObject> lathatok(Context c) {
        JSONArray a = jegyzetek(c);
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && !x.optBoolean("torolt")) l.add(x);
        }
        Collections.sort(l, (x, y) -> y.optString("modositva").compareTo(x.optString("modositva")));
        return l;
    }

    static boolean vanPiszkos(Context c) {
        JSONArray a = jegyzetek(c);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optBoolean("piszkos")) return true;
        return false;
    }

    /** A jegyzet címe: az első nem üres sora (listajel nélkül). */
    static String cim(String szoveg) {
        for (String s : (szoveg == null ? "" : szoveg).split("\n")) {
            String t = s.replaceFirst("^\\s*-\\s*\\[[ xX]\\](\\{[a-z]+\\})?\\s*", "").trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    static List<String> hazak(Context c) {
        List<String> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("hazak", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(a.getString(i));
        } catch (Exception ignored) { }
        return l;
    }

    static void mentHazak(Context c, JSONArray a) {
        p(c).edit().putString("hazak", a.toString()).apply();
    }

    // ---- Hívók névsora: {id, nev, haz, szam, datum, piszkos, verzio} ----

    static synchronized JSONArray nevsor(Context c) {
        try { return new JSONArray(p(c).getString("nevsor", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static synchronized void mentNevsor(Context c, JSONArray a) {
        p(c).edit().putString("nevsor", a.toString()).apply();
    }

    /** Név/ház javítása a telefonon: helyben azonnal, a szerverre a következő szinkronnal. */
    static synchronized void nevsorJavit(Context c, String id, String nev, String haz) {
        JSONArray a = nevsor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || !id.equals(x.optString("id"))) continue;
            try {
                x.put("nev", nev).put("haz", haz).put("piszkos", true).put("verzio", x.optInt("verzio") + 1);
            } catch (Exception ignored) { }
        }
        mentNevsor(c, a);
    }
}
