package hu.lanna.seged;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Hívás a háttérprogramhoz (Társasházkezelés webapp, doPost {muvelet: …}). */
final class Api {
    private Api() {}

    /** Hálózati hiba (nincs net, időtúllépés): később újrapróbáljuk. */
    static final class NincsNet extends IOException {
        NincsNet(String m, Throwable ok) { super(m, ok); }
    }

    static JSONObject hiv(JSONObject keres) throws IOException {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(BuildConfig.SZERVER).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            try (OutputStream o = c.getOutputStream()) {
                o.write(keres.toString().getBytes(StandardCharsets.UTF_8));
            }
            int kod = c.getResponseCode();
            String szoveg;
            if (kod >= 300 && kod < 400) {
                // Az Apps Script a választ egy átirányított címen adja vissza (GET).
                String hova = c.getHeaderField("Location");
                c.disconnect();
                HttpURLConnection g = (HttpURLConnection) new URL(hova).openConnection();
                g.setConnectTimeout(20000);
                g.setReadTimeout(60000);
                szoveg = olvas(g.getInputStream());
                g.disconnect();
            } else {
                szoveg = olvas(kod >= 400 ? c.getErrorStream() : c.getInputStream());
                c.disconnect();
            }
            try {
                return new JSONObject(szoveg);
            } catch (Exception e) {
                throw new IOException("Érthetetlen válasz a szervertől.");
            }
        } catch (java.net.UnknownHostException | java.net.SocketTimeoutException | java.net.ConnectException e) {
            throw new NincsNet("Nincs kapcsolat.", e);
        } catch (javax.net.ssl.SSLException e) {
            throw new NincsNet("Nincs kapcsolat.", e);
        }
    }

    static String olvas(InputStream be) throws IOException {
        if (be == null) return "";
        ByteArrayOutputStream ki = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = be.read(b)) > 0) ki.write(b, 0, n);
        be.close();
        return ki.toString("UTF-8");
    }
}
