package hu.lanna.seged;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Könyvelés az appban (Kira 2026-12-15): ugyanaz a Könyvelés program, teljes képernyőn,
 * telefonon saját telefonos kinézettel (a Társasházkezelés adja: telefon_konyveles_app), tableten a gépi kinézet.
 */
public class KonyvelesActivity extends Activity {

    private static final String DEP = "AKfycbyKyDjnUNysFdoQCiazu62jgEKgwTBdTgUtSdTUFgDxUHtjAhRdSEjmK0yjYKOsGBds";
    private static final String ALAP = "https://script.google.com/macros/s/" + DEP + "/";
    private static final String CIM = ALAP + "exec?nyers=1";

    private WebView web;
    private FrameLayout gyoker;
    private View tolt;
    private ValueCallback<Uri[]> fajlVar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF10042A);
        getWindow().setNavigationBarColor(0xFF10042A);
        gyoker = new FrameLayout(this);
        gyoker.setBackgroundColor(0xFF10042A);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " LANNAapp");
        web.setBackgroundColor(0xFF10042A);
        web.addJavascriptInterface(new Hid(), "LANNA");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                kulso(r.getUrl().toString());
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (tolt != null) { gyoker.removeView(tolt); tolt = null; }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fajlVar != null) fajlVar.onReceiveValue(null);
                fajlVar = cb;
                try {
                    Intent i = p.createIntent();
                    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                    startActivityForResult(Intent.createChooser(i, null), 7);
                } catch (Exception e) {
                    fajlVar = null;
                    return false;
                }
                return true;
            }
        });
        gyoker.addView(web, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout t = new FrameLayout(this);
        t.setBackgroundColor(0xFF10042A);
        ProgressBar pb = new ProgressBar(this);
        t.addView(pb, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        tolt = t;
        gyoker.addView(t, new FrameLayout.LayoutParams(-1, -1));
        setContentView(gyoker);

        new Thread(this::betolt).start();
    }

    /** Könyvelés oldal + telefonos csomag letöltése, aztán megjelenítés. */
    private void betolt() {
        String oldal;
        try {
            oldal = letolt(CIM);
        } catch (IOException e) {
            runOnUiThread(() -> hibaKiir("Nincs kapcsolat."));
            return;
        }
        String css = "", js = "";
        File gyorsitar = new File(getFilesDir(), "konyveles_app.json");
        JSONObject csomag = null;
        try {
            JSONObject k = new JSONObject();
            k.put("muvelet", "telefon_konyveles_app");
            JSONObject v = Api.hiv(this, k);
            if (v.optBoolean("siker")) {
                csomag = v;
                try (OutputStream o = new FileOutputStream(gyorsitar)) { o.write(v.toString().getBytes(StandardCharsets.UTF_8)); }
            }
        } catch (Exception ignored) { }
        if (csomag == null && gyorsitar.exists()) {
            try { csomag = new JSONObject(new String(Files.readAllBytes(gyorsitar.toPath()), StandardCharsets.UTF_8)); } catch (Exception ignored) { }
        }
        if (csomag != null) { css = csomag.optString("css"); js = csomag.optString("js"); }
        String html = "<!DOCTYPE html><html class=\"lapp\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\"></head><body>"
                + oldal
                + "<style id=\"appcss\">" + css + "</style>"
                + "<script>" + js.replace("</script", "<\\/script") + "</script></body></html>";
        runOnUiThread(() -> web.loadDataWithBaseURL(ALAP, html, "text/html", "utf-8", null));
    }

    private static String letolt(String cim) throws IOException {
        for (int i = 0; i < 5; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cim).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(90000);
            int kod = c.getResponseCode();
            if (kod >= 300 && kod < 400) {
                cim = c.getHeaderField("Location");
                c.disconnect();
                continue;
            }
            if (kod >= 400) { c.disconnect(); throw new IOException("HTTP " + kod); }
            String s = Api.olvas(c.getInputStream());
            c.disconnect();
            return s;
        }
        throw new IOException("Túl sok átirányítás.");
    }

    private void hibaKiir(String szoveg) {
        if (tolt == null) return;
        FrameLayout t = (FrameLayout) tolt;
        t.removeAllViews();
        TextView tv = new TextView(this);
        tv.setText(szoveg + "\n\nÉrintsd meg az újrapróbáláshoz.");
        tv.setTextColor(0xFFE9E4FF);
        tv.setTextSize(17);
        tv.setGravity(Gravity.CENTER);
        t.addView(tv, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        t.setOnClickListener(v -> {
            t.setOnClickListener(null);
            t.removeAllViews();
            t.addView(new ProgressBar(this), new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            new Thread(this::betolt).start();
        });
    }

    private void kulso(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) { }
    }

    @Override
    protected void onActivityResult(int kerdes, int eredmeny, Intent adat) {
        if (kerdes == 7 && fajlVar != null) {
            fajlVar.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(eredmeny, adat));
            fajlVar = null;
            return;
        }
        super.onActivityResult(kerdes, eredmeny, adat);
    }

    @Override
    public void onBackPressed() {
        if (tolt != null) { super.onBackPressed(); return; }
        web.evaluateJavascript("(function(){try{return window.lappVissza?!!lappVissza():false}catch(e){return false}})()", v -> {
            if (!"true".equals(v)) finish();
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }

    /** Az oldal JS-ből hívható funkciók (window.LANNA). */
    private final class Hid {
        @JavascriptInterface
        public void nyomtat(String cim) {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                String n = cim == null || cim.isEmpty() ? "Könyvelés" : cim;
                pm.print(n, web.createPrintDocumentAdapter(n), new PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
            });
        }

        /** PDF (base64) megnyitása a telefon nyomtatás / mentés PDF-be ablakában. */
        @JavascriptInterface
        public void pdf(String b64, String nev) {
            byte[] adat = Base64.decode(b64, Base64.DEFAULT);
            String n = nev == null || nev.isEmpty() ? "Dokumentum" : nev;
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                pm.print(n, new PdfAdapter(adat, n), null);
            });
        }

        /** A telefonos Tulajdonosi adatok (egyenlegközlővel) a megadott ház lakásaival. */
        @JavascriptInterface
        public void tulajdonosok(String haz) {
            runOnUiThread(() -> {
                Intent i = new Intent(KonyvelesActivity.this, TulajdonosokActivity.class);
                if (haz != null && !haz.isEmpty()) i.putExtra("haz", haz);
                startActivity(i);
            });
        }

        @JavascriptInterface
        public void kulsoNyit(String url) {
            runOnUiThread(() -> kulso(url));
        }
    }

    /** Kész PDF bájtok átadása a nyomtatásnak. */
    private static final class PdfAdapter extends PrintDocumentAdapter {
        private final byte[] adat;
        private final String nev;

        PdfAdapter(byte[] adat, String nev) { this.adat = adat; this.nev = nev; }

        @Override
        public void onLayout(PrintAttributes regi, PrintAttributes uj, CancellationSignal cs, LayoutResultCallback cb, Bundle e) {
            if (cs.isCanceled()) { cb.onLayoutCancelled(); return; }
            cb.onLayoutFinished(new PrintDocumentInfo.Builder(nev + ".pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true);
        }

        @Override
        public void onWrite(PageRange[] lapok, ParcelFileDescriptor cel, CancellationSignal cs, WriteResultCallback cb) {
            try (OutputStream o = new FileOutputStream(cel.getFileDescriptor())) {
                o.write(adat);
                cb.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            } catch (IOException ex) {
                cb.onWriteFailed(ex.getMessage());
            }
        }
    }
}
