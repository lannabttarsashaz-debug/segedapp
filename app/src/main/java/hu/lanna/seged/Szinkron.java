package hu.lanna.seged;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** A jegyzetek oda-vissza szinkronja a szerverrel. Egyszerre csak egy fut. */
final class Szinkron {
    private Szinkron() {}

    /** Feltölti a telefonon változott jegyzeteket, majd letölti a szerver állapotát. */
    static synchronized void futtat(Context c) throws Exception {
        Fotok.felkuld(c);
        felkuld(c);
        nevsorFelkuld(c);
        letolt(c);
        Fotok.letoltHianyzo(c);
        JegyzetWidget.frissit(c);
    }

    static void felkuld(Context c) throws Exception {
        JSONArray a = Tar.jegyzetek(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j == null || !j.optBoolean("piszkos")) continue;
            String lid = j.optString("lid"), id = j.optString("id");
            int verzio = j.optInt("verzio");
            JSONObject k = new JSONObject().put("lid", lid).put("jegyzet_id", id);
            if (j.optBoolean("torolt")) {
                k.put("muvelet", "telefon_jegyzet_torles").put("muvelet_id", "tel-" + lid + "-torles");
            } else {
                k.put("muvelet", "telefon_jegyzet_ment").put("muvelet_id", "tel-" + lid + "-v" + verzio)
                        .put("szoveg", j.optString("szoveg")).put("haz", j.optString("haz")).put("tipus", j.optString("tipus"))
                        .put("alap_modositva", j.optString("szerver_modositva"))
                        .put("fotok", j.optJSONArray("fotok") == null ? new JSONArray() : j.optJSONArray("fotok"));
            }
            JSONObject v = Api.hiv(c, k); // nincs net: kivétel, a többit is később
            frissitHelyben(c, lid, verzio, v, j.optBoolean("torolt"));
        }
    }

    // A válasz beírása a helyi másolatba (közben a felhasználó tovább írhatott: a verzió dönt).
    private static synchronized void frissitHelyben(Context c, String lid, int kuldottVerzio, JSONObject v, boolean torles) {
        JSONArray a = Tar.jegyzetek(c);
        JSONArray uj = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            if (lid.equals(x.optString("lid"))) {
                try {
                    if (v.optBoolean("siker")) {
                        if (torles) continue;
                        String sid = v.optString("jegyzet_id");
                        if (!sid.isEmpty()) x.put("id", sid);
                        String sm = v.optString("modositva");
                        if (!sm.isEmpty()) x.put("szerver_modositva", sm);
                        if (x.optInt("verzio") == kuldottVerzio) x.put("piszkos", false);
                        x.remove("hiba");
                    } else {
                        x.put("hiba", v.optString("hiba"));
                    }
                } catch (Exception ignored) { }
            }
            uj.put(x);
        }
        Tar.ment(c, uj);
    }

    static void letolt(Context c) throws Exception {
        JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_jegyzetek"));
        if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
        JSONArray s = v.optJSONArray("jegyzetek");
        if (s == null) s = new JSONArray();
        osszefesul(c, s);
        JSONArray n = v.optJSONArray("nevsor");
        if (n != null) nevsorOsszefesul(c, n);
        JSONArray h = v.optJSONArray("hazak");
        if (h != null) Tar.mentHazak(c, h);
    }

    private static synchronized void osszefesul(Context c, JSONArray szerver) throws Exception {
        Map<String, JSONObject> sz = new HashMap<>();
        for (int i = 0; i < szerver.length(); i++) {
            JSONObject x = szerver.getJSONObject(i);
            sz.put(x.optString("jegyzet_id"), x);
        }
        JSONArray a = Tar.jegyzetek(c);
        JSONArray uj = new JSONArray();
        Map<String, Boolean> megvan = new HashMap<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            String id = x.optString("id");
            if (x.optBoolean("piszkos")) { // a telefonon változott: az marad
                uj.put(x);
                if (!id.isEmpty()) megvan.put(id, true);
                continue;
            }
            JSONObject s = sz.get(id);
            if (s == null) continue; // a szerveren már nincs (máshol törölték)
            x.put("szoveg", s.optString("szoveg")).put("haz", s.optString("haz")).put("tipus", s.optString("tipus")).put("modositva", s.optString("modositva"))
                    .put("fotok", s.optJSONArray("fotok") == null ? new JSONArray() : s.optJSONArray("fotok"))
                    .put("szerver_modositva", s.optString("modositva"));
            uj.put(x);
            megvan.put(id, true);
        }
        for (String id : sz.keySet()) {
            if (megvan.containsKey(id)) continue;
            JSONObject s = sz.get(id);
            uj.put(new JSONObject().put("lid", "s" + id).put("id", id).put("szoveg", s.optString("szoveg"))
                    .put("haz", s.optString("haz")).put("tipus", s.optString("tipus")).put("modositva", s.optString("modositva"))
                    .put("szerver_modositva", s.optString("modositva")).put("piszkos", false).put("verzio", 0)
                    .put("fotok", s.optJSONArray("fotok") == null ? new JSONArray() : s.optJSONArray("fotok")));
        }
        Tar.ment(c, uj);
    }

    static void nevsorFelkuld(Context c) throws Exception {
        JSONArray a = Tar.nevsor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || !x.optBoolean("piszkos")) continue;
            String id = x.optString("id");
            int verzio = x.optInt("verzio");
            JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_nevsor_ment")
                    .put("muvelet_id", "nev-" + id + "-v" + verzio).put("id", id)
                    .put("nev", x.optString("nev")).put("haz", x.optString("haz")));
            if (v.optBoolean("siker")) nevsorTiszta(c, id, verzio);
        }
    }

    private static synchronized void nevsorTiszta(Context c, String id, int verzio) throws Exception {
        JSONArray a = Tar.nevsor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && id.equals(x.optString("id")) && x.optInt("verzio") == verzio) x.put("piszkos", false);
        }
        Tar.mentNevsor(c, a);
    }

    private static synchronized void nevsorOsszefesul(Context c, JSONArray szerver) throws Exception {
        Map<String, JSONObject> helyi = new HashMap<>();
        JSONArray a = Tar.nevsor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && x.optBoolean("piszkos")) helyi.put(x.optString("id"), x);
        }
        JSONArray uj = new JSONArray();
        for (int i = 0; i < szerver.length(); i++) {
            JSONObject s = szerver.getJSONObject(i);
            JSONObject h = helyi.get(s.optString("id"));
            uj.put(h != null ? h : s.put("piszkos", false).put("verzio", 0));
        }
        Tar.mentNevsor(c, uj);
    }
}
