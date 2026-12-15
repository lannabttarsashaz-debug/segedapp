package hu.lanna.seged;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * A mentésre váró telefonos számlák (net nélkül is lehet menteni: amint van net, felmegy).
 * Elem: {lid, hb (helyettesítő bizonylat kódja, ha az), haz, honap, nap, szallito, osszeg, sorszam, gkod, kp, megkerdezem, megis, pdf (fájl útja), hiba}
 * hiba = a szerver visszautasította (pl. dupla): nem küldjük újra magától, Kira dönt róla a Számla képernyőn.
 */
final class Szamlak {
    private Szamlak() {}

    static File mappa(Context c) {
        File f = new File(c.getFilesDir(), "szamlak");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    static synchronized JSONArray sor(Context c) {
        try { return new JSONArray(Tar.p(c).getString("szamla_sor", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static synchronized void mentSor(Context c, JSONArray a) {
        Tar.p(c).edit().putString("szamla_sor", a.toString()).apply();
    }

    static synchronized void hozzaad(Context c, JSONObject j) {
        JSONArray a = sor(c);
        a.put(j);
        mentSor(c, a);
    }

    static synchronized void kivesz(Context c, String lid) {
        JSONArray a = sor(c), uj = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j == null) continue;
            if (lid.equals(j.optString("lid"))) { new File(j.optString("pdf")).delete(); continue; }
            uj.put(j);
        }
        mentSor(c, uj);
    }

    static synchronized void jelol(Context c, String lid, String hiba, boolean dupla) {
        JSONArray a = sor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j != null && lid.equals(j.optString("lid"))) {
                try { j.put("hiba", hiba == null ? "" : hiba); j.put("dupla", dupla); } catch (Exception ignored) { }
            }
        }
        mentSor(c, a);
    }

    static synchronized void megisKuld(Context c, String lid) {
        JSONArray a = sor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j != null && lid.equals(j.optString("lid"))) {
                try { j.put("hiba", ""); j.put("megis", true); } catch (Exception ignored) { }
            }
        }
        mentSor(c, a);
    }

    static List<JSONObject> elakadtak(Context c) {
        List<JSONObject> l = new ArrayList<>();
        JSONArray a = sor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j != null && !j.optString("hiba").isEmpty()) l.add(j);
        }
        return l;
    }

    /** Egy számla elküldése. Vissza: a szerver válasza. Net nélkül Api.NincsNet kivétel. */
    static JSONObject kuld(Context c, JSONObject j) throws Exception {
        byte[] pdf = SzamlaPdf.olvas(new File(j.optString("pdf")));
        if (!j.optString("hb").isEmpty()) {
            // Helyettesítő bizonylat: csak a kód és a PDF megy, a Könyvelés tudja, hová tartozik.
            return Api.hiv(c, new JSONObject()
                    .put("muvelet", "telefon_helyettesito_ment")
                    .put("muvelet_id", "tel-hb-" + j.optString("lid"))
                    .put("kod", j.optString("hb"))
                    .put("pdf", Base64.encodeToString(pdf, Base64.NO_WRAP)));
        }
        JSONObject k = new JSONObject()
                .put("muvelet", "telefon_szamla_ment")
                .put("muvelet_id", "tel-szamla-" + j.optString("lid") + (j.optBoolean("megis") ? "-megis" : ""))
                .put("lid", j.optString("lid"))
                .put("haz", j.optString("haz"))
                .put("honap", j.optString("honap"))
                .put("nap", j.optString("nap"))
                .put("szallito", j.optString("szallito"))
                .put("osszeg", j.optString("osszeg"))
                .put("sorszam", j.optString("sorszam"))
                .put("gkod", j.optString("gkod"))
                .put("kp", j.optBoolean("kp"))
                .put("megkerdezem", j.optBoolean("megkerdezem"))
                .put("megis", j.optBoolean("megis"))
                .put("pdf", Base64.encodeToString(pdf, Base64.NO_WRAP));
        return Api.hiv(c, k);
    }

    /** A várakozók felküldése (szinkronkor). Ami hibával jött vissza, megjelölve marad. */
    static void felkuld(Context c) throws Exception {
        JSONArray a = sor(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j == null || !j.optString("hiba").isEmpty()) continue;
            JSONObject v = kuld(c, j); // nincs net: kivétel, a többit is később
            if (v.optBoolean("siker")) kivesz(c, j.optString("lid"));
            else jelol(c, j.optString("lid"), v.optString("hiba", "Nem sikerült menteni."), v.optBoolean("dupla"));
        }
    }
}
