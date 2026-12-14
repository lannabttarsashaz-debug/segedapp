package hu.lanna.seged;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** A tulajdonosi adatok a telefonon (a Könyvelésből; csak olvasás). Net nélkül az utolsó letöltött változat. */
final class Tulajdonosok {
    private Tulajdonosok() {}

    private static File fajl(Context c) { return new File(c.getFilesDir(), "tulajdonosok.json"); }

    static JSONArray hazak(Context c) {
        try {
            String s = new String(SzamlaPdf.olvas(fajl(c)), StandardCharsets.UTF_8);
            return new JSONObject(s).optJSONArray("hazak");
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Letölti a friss adatokat; true, ha változott. */
    static boolean frissit(Context c) throws Exception {
        JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_tulajdonosok"));
        if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
        JSONObject ment = new JSONObject().put("hazak", v.optJSONArray("hazak"));
        String uj = ment.toString();
        String regi = "";
        try { regi = new String(SzamlaPdf.olvas(fajl(c)), StandardCharsets.UTF_8); } catch (Exception ignored) { }
        if (uj.equals(regi)) return false;
        File tmp = new File(c.getFilesDir(), "tulajdonosok.tmp");
        try (FileOutputStream f = new FileOutputStream(tmp)) { f.write(uj.getBytes(StandardCharsets.UTF_8)); }
        tmp.renameTo(fajl(c));
        return true;
    }
}
