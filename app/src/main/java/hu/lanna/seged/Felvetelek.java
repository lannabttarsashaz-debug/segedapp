package hu.lanna.seged;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.CallLog;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;

/**
 * Az új hangfelvételek (telefon Recordings mappája, ide jönnek az óráról is) feltöltése a Drive-on
 * a Hangjegyzetek mappába. Folytatható feltöltés: ha megszakad, onnan megy tovább, ahol abbamaradt.
 * Csak az app első indítása után készült felvételeket viszi.
 */
final class Felvetelek {
    private Felvetelek() {}

    private static final int DARAB = 4 * 1024 * 1024; // 256 KB többszöröse kell

    static String engedelyNeve() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    static boolean vanEngedely(Context c) {
        return c.checkSelfPermission(engedelyNeve()) == PackageManager.PERMISSION_GRANTED;
    }

    static void kezdopont(Context c) {
        SharedPreferences p = Tar.p(c);
        if (!p.contains("felv_alap")) p.edit().putLong("felv_alap", System.currentTimeMillis() / 1000).apply();
    }

    static synchronized void futtat(Context c) throws Exception {
        if (!vanEngedely(c)) return;
        kezdopont(c);
        SharedPreferences p = Tar.p(c);
        long alap = p.getLong("felv_alap", System.currentTimeMillis() / 1000);
        Set<String> kesz = new HashSet<>(p.getStringSet("felv_kesz", new HashSet<>()));
        long most = System.currentTimeMillis() / 1000;

        String[] osz = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.DURATION};
        // Új = a mappába is 19:40 után került, ÉS a tartalma is akkor készült (a régi fájl dátuma
        // nem változik, ha csak hozzányúlnak, pl. másoláskor a telefon újra beolvassa).
        String hol = MediaStore.Audio.Media.RELATIVE_PATH + " LIKE ? AND " + MediaStore.Audio.Media.DATE_ADDED + " > ? AND "
                + MediaStore.Audio.Media.DATE_MODIFIED + " > ?";
        String[] ertek = {"Recordings/%", String.valueOf(alap), String.valueOf(alap)};
        Uri gyujt = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        try (Cursor k = c.getContentResolver().query(gyujt, osz, hol, ertek, MediaStore.Audio.Media.DATE_ADDED)) {
            if (k == null) return;
            while (k.moveToNext()) {
                String id = String.valueOf(k.getLong(0));
                if (kesz.contains(id)) continue;
                String nev = k.getString(1);
                long meret = k.getLong(2);
                String mime = k.getString(3);
                long modositva = k.getLong(4);
                if (meret <= 0 || most - modositva < 20) continue; // még íródik
                Uri fajl = ContentUris.withAppendedId(gyujt, k.getLong(0));
                String szam = hivoSzama(c, modositva, k.getLong(5) / 1000);
                // hívás felvétele: mentett névjegynél szám nélkül (a Névsor csak ismeretlen számokból épül)
                if (szam != null) nev = szam.isEmpty() ? "Hívás - " + nev : "Hívás " + szam + " - " + nev;
                if (feltolt(c, id, fajl, nev, meret, mime == null ? "audio/mpeg" : mime)) {
                    kesz.add(id);
                    p.edit().putStringSet("felv_kesz", new HashSet<>(kesz)).remove("felv_url_" + id).apply();
                }
            }
        }
    }

    private static boolean feltolt(Context c, String id, Uri fajl, String nev, long meret, String mime) throws Exception {
        SharedPreferences p = Tar.p(c);
        String url = p.getString("felv_url_" + id, null);
        if (url == null) {
            JSONObject v = Api.hiv(c, new JSONObject().put("muvelet", "telefon_feltoltes_kezdes")
                    .put("nev", nev).put("meret", meret).put("mime", mime));
            if (!v.optBoolean("siker")) throw new Exception(v.optString("hiba"));
            if (v.optBoolean("kesz")) return true; // már fent van
            url = v.getString("url");
            p.edit().putString("felv_url_" + id, url).apply();
        }
        long honnan = hol(url, meret);
        if (honnan < 0) return true; // már kész
        if (honnan == -2) { // lejárt a feltöltés: újrakezdjük
            p.edit().remove("felv_url_" + id).apply();
            return false;
        }
        try (InputStream be = c.getContentResolver().openInputStream(fajl)) {
            if (be == null) return false;
            long kihagy = honnan;
            while (kihagy > 0) { long n = be.skip(kihagy); if (n <= 0) break; kihagy -= n; }
            byte[] b = new byte[DARAB];
            while (honnan < meret) {
                int hossz = 0;
                while (hossz < DARAB) {
                    int n = be.read(b, hossz, DARAB - hossz);
                    if (n <= 0) break;
                    hossz += n;
                }
                if (hossz == 0) break;
                HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                h.setRequestMethod("PUT");
                h.setDoOutput(true);
                h.setConnectTimeout(20000);
                h.setReadTimeout(120000);
                h.setFixedLengthStreamingMode(hossz);
                h.setRequestProperty("Content-Range", "bytes " + honnan + "-" + (honnan + hossz - 1) + "/" + meret);
                try (OutputStream o = h.getOutputStream()) { o.write(b, 0, hossz); }
                int kod = h.getResponseCode();
                h.disconnect();
                if (kod == 200 || kod == 201) return true;
                if (kod != 308) throw new IOException("Feltöltési hiba: " + kod);
                honnan += hossz;
            }
        }
        return hol(url, meret) == -1;
    }

    static boolean vanHivasEngedely(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Az órán felvett hívás száma: az a hívás a híváslistában, amelyik a felvétel idejére esik
     * (a fájl az óráról kb. 1 perc alatt jön át, ezért 3 perc ráhagyás). Csak a nem mentett számoké,
     * a névjegyek között lévőké nem kell.
     */
    static String hivoSzama(Context c, long vegeMp, long hosszMp) {
        if (!vanHivasEngedely(c)) return null;
        long ablakVege = vegeMp * 1000, ablakEleje = (vegeMp - Math.max(hosszMp, 0) - 180) * 1000;
        String[] osz = {CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.CACHED_NAME};
        String hol = CallLog.Calls.DATE + " < ? AND " + CallLog.Calls.DATE + " > ? AND " + CallLog.Calls.DURATION + " > 0";
        String[] ertek = {String.valueOf(ablakVege), String.valueOf(ablakEleje - 3 * 3600 * 1000L)};
        String legjobb = null, legNev = null;
        long legAtfedes = 10000;
        try (Cursor k = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, osz, hol, ertek, null)) {
            if (k == null) return null;
            while (k.moveToNext()) {
                long eleje = k.getLong(1), vege = eleje + k.getLong(2) * 1000;
                long atfedes = Math.min(vege, ablakVege) - Math.max(eleje, ablakEleje);
                if (atfedes > legAtfedes) { legAtfedes = atfedes; legjobb = k.getString(0); legNev = k.getString(3); }
            }
        } catch (SecurityException e) {
            return null;
        }
        if (legjobb == null) return null;
        if (legNev != null && !legNev.trim().isEmpty()) return "";
        return legjobb.replaceAll("[^0-9+]", "");
    }

    /** Hol tart a feltöltés: következő bájt; -1 = kész; -2 = érvénytelen. */
    private static long hol(String url, long meret) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setRequestMethod("PUT");
        h.setDoOutput(true);
        h.setFixedLengthStreamingMode(0);
        h.setRequestProperty("Content-Range", "bytes */" + meret);
        h.getOutputStream().close();
        int kod = h.getResponseCode();
        String tartomany = h.getHeaderField("Range");
        h.disconnect();
        if (kod == 200 || kod == 201) return -1;
        if (kod == 308) {
            if (tartomany == null) return 0;
            return Long.parseLong(tartomany.substring(tartomany.indexOf('-') + 1).trim()) + 1;
        }
        if (kod == 404 || kod == 410) return -2;
        throw new IOException("Feltöltési hiba: " + kod);
    }
}
