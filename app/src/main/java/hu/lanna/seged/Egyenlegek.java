package hu.lanna.seged;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** A tulajdonosok egyenlegei a telefonon (a Könyvelés Befizetések számolásából; csak olvasás). Net nélkül az utolsó letöltött. */
final class Egyenlegek {
    private Egyenlegek() {}

    private static File fajl(Context c) { return new File(c.getFilesDir(), "egyenlegek.json"); }

    /** Házanként: ház neve → {ho, sorok: albetét id → sor}. */
    static Map<String, Object[]> betolt(Context c) {
        Map<String, Object[]> m = new HashMap<>();
        try {
            JSONArray h = new JSONObject(new String(SzamlaPdf.olvas(fajl(c)), StandardCharsets.UTF_8)).optJSONArray("hazak");
            for (int i = 0; h != null && i < h.length(); i++) {
                JSONObject x = h.optJSONObject(i);
                Map<String, JSONObject> sorok = new HashMap<>();
                JSONArray s = x.optJSONArray("sorok");
                for (int k = 0; s != null && k < s.length(); k++) {
                    JSONObject r = s.optJSONObject(k);
                    if (r != null) sorok.put(r.optString("id"), r);
                }
                m.put(x.optString("nev"), new Object[]{x.optString("ho"), sorok});
            }
        } catch (Exception ignored) { }
        return m;
    }

    /** Letölti a friss egyenlegeket; true, ha változott. */
    static boolean frissit(Context c) throws Exception {
        JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_egyenlegek"));
        if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
        String uj = new JSONObject().put("hazak", v.optJSONArray("hazak")).toString();
        String regi = "";
        try { regi = new String(SzamlaPdf.olvas(fajl(c)), StandardCharsets.UTF_8); } catch (Exception ignored) { }
        if (uj.equals(regi)) return false;
        File tmp = new File(c.getFilesDir(), "egyenlegek.tmp");
        try (FileOutputStream f = new FileOutputStream(tmp)) { f.write(uj.getBytes(StandardCharsets.UTF_8)); }
        tmp.renameTo(fajl(c));
        return true;
    }
}
