package hu.lanna.seged;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A hívókártya adatai egy telefonszámhoz, a telefonon tárolt adatokból (net nélkül is):
 * tulajdonos (Tulajdonosi adatok), Névsor, a hozzá tartozó jegyzetek, egyenleg.
 */
final class Hivo {
    String nev = "", haz = "", hely = "", albId = "";
    List<JSONObject> megjek = new ArrayList<>();
    final List<String> emailek = new ArrayList<>();
    final List<JSONObject> jegyzetek = new ArrayList<>();
    Double egyenleg = null;
    String egyenlegHo = "";

    private Hivo() {}

    /** A szám utolsó 9 jegye (06 30…, +36 30…, 36 30… egyformán). */
    static String kulcs(String szam) {
        String d = szam == null ? "" : szam.replaceAll("\\D", "");
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    private static String norm(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** null, ha a szám ismeretlen (ilyenkor nincs kártya). */
    static Hivo keres(Context c, String szam) {
        String k = kulcs(szam);
        if (k.length() < 7) return null;
        Hivo h = new Hivo();
        // 1. tulajdonos
        JSONArray hazak = Tulajdonosok.hazak(c);
        kint:
        for (int i = 0; hazak != null && i < hazak.length(); i++) {
            JSONObject hz = hazak.optJSONObject(i);
            JSONArray al = hz.optJSONArray("alb");
            for (int j = 0; al != null && j < al.length(); j++) {
                JSONObject a = al.optJSONObject(j);
                JSONArray t = a.optJSONArray("tel");
                for (int x = 0; t != null && x < t.length(); x++) {
                    if (!k.equals(kulcs(t.optString(x)))) continue;
                    JSONArray nv = a.optJSONArray("nevek");
                    h.nev = nv != null && nv.length() > 0 ? nv.optString(0) : "";
                    h.haz = hz.optString("nev");
                    h.albId = a.optString("id");
                    String lep = a.optString("lep");
                    h.hely = ((lep.isEmpty() ? "" : lep + " lph. ") + a.optString("emelet")).trim();
                    JSONArray e = a.optJSONArray("email");
                    for (int y = 0; e != null && y < e.length(); y++) h.emailek.add(e.optString(y));
                    break kint;
                }
            }
        }
        // 2. Névsor (hívásfelvételekből): név, ház, a hozzá írt jegyzetek
        Set<String> jegyzetIdk = new HashSet<>();
        JSONArray ns = Tar.nevsor(c);
        for (int i = 0; i < ns.length(); i++) {
            JSONObject x = ns.optJSONObject(i);
            if (x == null || !k.equals(kulcs(x.optString("szam")))) continue;
            if (h.nev.isEmpty()) h.nev = x.optString("nev");
            if (h.haz.isEmpty()) h.haz = x.optString("haz");
            for (String id : x.optString("jegyzet_id").split("[,;\\s]+")) if (!id.isEmpty()) jegyzetIdk.add(id);
        }
        if (h.nev.isEmpty() && h.haz.isEmpty() && jegyzetIdk.isEmpty()) return null;
        // 3. jegyzetek: a Névsor szerintiek, amelyekben a szám szerepel, vagy a teljes neve
        String nn = norm(h.nev);
        String[] nevSzavak = nn.isEmpty() ? new String[0] : nn.split(" ");
        for (JSONObject j : Tar.lathatok(c)) {
            String sz = j.optString("szoveg");
            boolean ez = jegyzetIdk.contains(j.optString("id"))
                    || sz.replaceAll("[\\s/\\-()]", "").contains(k)
                    || (nevSzavak.length >= 2 && mindBenne(" " + norm(sz) + " ", nevSzavak));
            if (ez) h.jegyzetek.add(j);
            if (h.jegyzetek.size() >= 3) break;
        }
        // tulajdonosi megjegyzés (Kira 2026-12-16)
        h.megjek = TulMegj.lista(c, h.haz, h.albId);
        // 4. egyenleg
        if (!h.albId.isEmpty()) {
            Object[] eh = Egyenlegek.betolt(c).get(h.haz);
            if (eh != null) {
                @SuppressWarnings("unchecked") Map<String, JSONObject> m = (Map<String, JSONObject>) eh[1];
                JSONObject r = m.get(h.albId);
                if (r != null && !r.isNull("egyenleg")) { h.egyenleg = r.optDouble("egyenleg"); h.egyenlegHo = (String) eh[0]; }
            }
        }
        return h;
    }

    private static boolean mindBenne(String szoveg, String[] szavak) {
        for (String s : szavak) if (s.length() > 1 && !szoveg.contains(" " + s + " ")) return false;
        return true;
    }
}
