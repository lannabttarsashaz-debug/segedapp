package hu.lanna.seged;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Saját, egyszerű kamera a jegyzetfotókhoz (Kira 2026-12-14): rögtön fotózik; bal alul a galéria legutóbbi képe,
 * arra bökve a galériából lehet választani (többet is). Több fotó is készülhet egymás után; a pipa (vagy a vissza)
 * visszaviszi a jegyzetbe. Eredmény: "fidek" = az elkészült fotók azonosítói (már a telefonon vannak).
 */
public class KameraActivity extends Activity {
    private static final int ENGEDELY = 1, GALERIA = 2;

    private int w;
    private TextureView elonezet;
    private ImageView galeriaGomb, utolso;
    private TextView darab;
    private final ArrayList<String> fidek = new ArrayList<>();

    private HandlerThread szal;
    private Handler hatter;
    private CameraDevice kamera;
    private CameraCaptureSession munkamenet;
    private ImageReader olvaso;
    private Size elonezetMeret, fotoMeret;
    private int erzekeloIrany = 90;
    private boolean fotozik = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        w = getResources().getDisplayMetrics().widthPixels;

        FrameLayout gyoker = new FrameLayout(this);
        gyoker.setBackgroundColor(0xFF000000);

        elonezet = new TextureView(this);
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(w, Math.round(w * 4f / 3f), Gravity.TOP);
        elp.topMargin = Math.round(w * 0.12f);
        gyoker.addView(elonezet, elp);

        FrameLayout also = new FrameLayout(this);
        int savMag = Math.round(w * 0.32f);
        gyoker.addView(also, new FrameLayout.LayoutParams(-1, savMag, Gravity.BOTTOM));

        // exponáló gomb: fehér kör, körülötte gyűrű
        View expo = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFFFFFFFF);
        g.setStroke(Math.round(w * 0.012f), 0xFF8A7AA6);
        expo.setBackground(g);
        int ed = Math.round(w * 0.2f);
        also.addView(expo, new FrameLayout.LayoutParams(ed, ed, Gravity.CENTER));
        expo.setOnClickListener(v -> fotoz());

        // galéria: a legutóbbi kép kicsiben (ha nincs engedély: ikon)
        galeriaGomb = new ImageView(this);
        galeriaGomb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        galeriaGomb.setClipToOutline(true);
        GradientDrawable gk = new GradientDrawable();
        gk.setCornerRadius(w * 0.025f);
        gk.setColor(0xFF2A2233);
        gk.setStroke(Math.max(2, Math.round(w * 0.004f)), 0xFFFFFFFF);
        galeriaGomb.setBackground(gk);
        int gd = Math.round(w * 0.14f);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(gd, gd, Gravity.CENTER_VERTICAL | Gravity.START);
        glp.leftMargin = Math.round(w * 0.08f);
        also.addView(galeriaGomb, glp);
        galeriaGomb.setOnClickListener(v -> galeria());

        // jobb oldalt: az utolsó fotó a darabszámmal; rábökve kész
        FrameLayout jobb = new FrameLayout(this);
        FrameLayout.LayoutParams jlp = new FrameLayout.LayoutParams(gd, gd, Gravity.CENTER_VERTICAL | Gravity.END);
        jlp.rightMargin = Math.round(w * 0.08f);
        also.addView(jobb, jlp);
        utolso = new ImageView(this);
        utolso.setScaleType(ImageView.ScaleType.CENTER_CROP);
        utolso.setClipToOutline(true);
        GradientDrawable uk = new GradientDrawable();
        uk.setShape(GradientDrawable.OVAL);
        uk.setColor(0xFF6E5A8E);
        utolso.setBackground(uk);
        utolso.setImageResource(R.drawable.ikon_pipa);
        int pp = Math.round(w * 0.035f);
        utolso.setPadding(pp, pp, pp, pp);
        utolso.setVisibility(View.INVISIBLE);
        jobb.addView(utolso, new FrameLayout.LayoutParams(-1, -1));
        darab = new TextView(this);
        darab.setTextColor(0xFFFFFFFF);
        darab.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w * 0.03f);
        darab.setGravity(Gravity.CENTER);
        GradientDrawable dk = new GradientDrawable();
        dk.setShape(GradientDrawable.OVAL);
        dk.setColor(0xFF261638);
        darab.setBackground(dk);
        int dd = Math.round(w * 0.055f);
        darab.setVisibility(View.GONE);
        jobb.addView(darab, new FrameLayout.LayoutParams(dd, dd, Gravity.TOP | Gravity.END));
        jobb.setOnClickListener(v -> kesz());

        setContentView(gyoker);

        List<String> kell = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) kell.add(Manifest.permission.CAMERA);
        if (checkSelfPermission(kepEngedely()) != PackageManager.PERMISSION_GRANTED && !Tar.p(this).getBoolean("kep_engedely_kerve", false)) {
            kell.add(kepEngedely());
            Tar.p(this).edit().putBoolean("kep_engedely_kerve", true).apply();
        }
        if (!kell.isEmpty()) requestPermissions(kell.toArray(new String[0]), ENGEDELY);
        galeriaKep();
    }

    private static String kepEngedely() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    @Override
    public void onRequestPermissionsResult(int k, String[] e, int[] r) {
        if (k != ENGEDELY) return;
        galeriaKep();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "A fotózáshoz kamera-engedély kell.", Toast.LENGTH_LONG).show();
        } else if (elonezet.isAvailable()) {
            kameraNyit();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        szal = new HandlerThread("kamera");
        szal.start();
        hatter = new Handler(szal.getLooper());
        if (elonezet.isAvailable()) kameraNyit();
        else elonezet.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int a, int b) { kameraNyit(); }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int a, int b) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
        });
    }

    @Override
    protected void onPause() {
        kameraZar();
        if (szal != null) { szal.quitSafely(); szal = null; hatter = null; }
        super.onPause();
    }

    @Override
    public void onBackPressed() { kesz(); }

    private void kesz() {
        Intent i = new Intent();
        i.putStringArrayListExtra("fidek", fidek);
        setResult(fidek.isEmpty() ? RESULT_CANCELED : RESULT_OK, i);
        finish();
    }

    // ---------------- kamera ----------------

    private void kameraNyit() {
        if (kamera != null || hatter == null) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
        try {
            String id = null;
            for (String x : cm.getCameraIdList()) {
                Integer f = cm.getCameraCharacteristics(x).get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == CameraCharacteristics.LENS_FACING_BACK) { id = x; break; }
            }
            if (id == null) id = cm.getCameraIdList()[0];
            CameraCharacteristics jell = cm.getCameraCharacteristics(id);
            Integer irany = jell.get(CameraCharacteristics.SENSOR_ORIENTATION);
            erzekeloIrany = irany == null ? 90 : irany;
            StreamConfigurationMap t = jell.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            fotoMeret = negyHarmad(t.getOutputSizes(android.graphics.ImageFormat.JPEG), 2600);
            elonezetMeret = negyHarmad(t.getOutputSizes(SurfaceTexture.class), 1920);
            olvaso = ImageReader.newInstance(fotoMeret.getWidth(), fotoMeret.getHeight(), android.graphics.ImageFormat.JPEG, 2);
            olvaso.setOnImageAvailableListener(this::fotoMegjott, hatter);
            cm.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) { kamera = d; munkamenetIndit(); }
                @Override public void onDisconnected(CameraDevice d) { d.close(); kamera = null; }
                @Override public void onError(CameraDevice d, int e) { d.close(); kamera = null; }
            }, hatter);
        } catch (Exception e) {
            Toast.makeText(this, "A kamerát nem tudom elindítani.", Toast.LENGTH_LONG).show();
        }
    }

    /** A legnagyobb 4:3 méret, aminek a hosszabb oldala legfeljebb 'max' (ha nincs ilyen: a legkisebb 4:3). */
    private static Size negyHarmad(Size[] meretek, int max) {
        Size legjobb = null, legkisebb = null;
        for (Size s : meretek) {
            if (s.getWidth() * 3 != s.getHeight() * 4) continue;
            if (legkisebb == null || s.getWidth() < legkisebb.getWidth()) legkisebb = s;
            if (s.getWidth() <= max && (legjobb == null || s.getWidth() > legjobb.getWidth())) legjobb = s;
        }
        if (legjobb != null) return legjobb;
        if (legkisebb != null) return legkisebb;
        return meretek[0];
    }

    private void munkamenetIndit() {
        try {
            SurfaceTexture st = elonezet.getSurfaceTexture();
            st.setDefaultBufferSize(elonezetMeret.getWidth(), elonezetMeret.getHeight());
            Surface felulet = new Surface(st);
            CaptureRequest.Builder kb = kamera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            kb.addTarget(felulet);
            kamera.createCaptureSession(Arrays.asList(felulet, olvaso.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession s) {
                    if (kamera == null) return;
                    munkamenet = s;
                    try {
                        kb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        kb.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                        s.setRepeatingRequest(kb.build(), null, hatter);
                    } catch (CameraAccessException ignored) { }
                }
                @Override public void onConfigureFailed(CameraCaptureSession s) { }
            }, hatter);
        } catch (Exception ignored) { }
    }

    private void kameraZar() {
        try { if (munkamenet != null) munkamenet.close(); } catch (Exception ignored) { }
        munkamenet = null;
        try { if (kamera != null) kamera.close(); } catch (Exception ignored) { }
        kamera = null;
        try { if (olvaso != null) olvaso.close(); } catch (Exception ignored) { }
        olvaso = null;
        fotozik = false;
    }

    private void fotoz() {
        if (kamera == null || munkamenet == null || fotozik) return;
        try {
            fotozik = true;
            CaptureRequest.Builder kb = kamera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            kb.addTarget(olvaso.getSurface());
            kb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            kb.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            kb.set(CaptureRequest.JPEG_ORIENTATION, erzekeloIrany);   // a kamera mindig álló helyzetben
            kb.set(CaptureRequest.JPEG_QUALITY, (byte) 90);
            munkamenet.capture(kb.build(), null, hatter);
            elonezet.animate().alpha(0.3f).setDuration(60).withEndAction(() -> elonezet.animate().alpha(1f).setDuration(120));
        } catch (Exception e) {
            fotozik = false;
        }
    }

    private void fotoMegjott(ImageReader r) {
        try (Image k = r.acquireNextImage()) {
            if (k == null) return;
            ByteBuffer buf = k.getPlanes()[0].getBuffer();
            byte[] adat = new byte[buf.remaining()];
            buf.get(adat);
            File tmp = new File(getCacheDir(), "kamera.jpg");
            try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(adat); }
            String fid = Fotok.hozzaad(this, Uri.fromFile(tmp));
            tmp.delete();
            runOnUiThread(() -> ujFoto(fid));
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "A fotót nem sikerült elmenteni.", Toast.LENGTH_LONG).show());
        } finally {
            fotozik = false;
        }
    }

    private void ujFoto(String fid) {
        fidek.add(fid);
        Bitmap b = Fotok.kicsi(this, fid, Math.round(w * 0.14f));
        if (b != null) { utolso.setImageBitmap(b); utolso.setPadding(0, 0, 0, 0); }
        utolso.setVisibility(View.VISIBLE);
        darab.setText(String.valueOf(fidek.size()));
        darab.setVisibility(View.VISIBLE);
    }

    // ---------------- galéria ----------------

    /** A galéria legutóbbi képe a kis ablakba (engedély nélkül csak egy ikon). */
    private void galeriaKep() {
        galeriaGomb.setImageResource(R.drawable.ikon_galeria);
        int p = Math.round(w * 0.03f);
        galeriaGomb.setPadding(p, p, p, p);
        if (checkSelfPermission(kepEngedely()) != PackageManager.PERMISSION_GRANTED) return;
        new Thread(() -> {
            try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Images.Media._ID}, null, null, MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                if (c == null || !c.moveToFirst()) return;
                Uri u = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0));
                int m = Math.round(w * 0.14f);
                Bitmap b = Build.VERSION.SDK_INT >= 29
                        ? getContentResolver().loadThumbnail(u, new Size(m * 2, m * 2), null)
                        : MediaStore.Images.Thumbnails.getThumbnail(getContentResolver(), c.getLong(0), MediaStore.Images.Thumbnails.MINI_KIND, null);
                if (b != null) runOnUiThread(() -> { galeriaGomb.setPadding(0, 0, 0, 0); galeriaGomb.setImageBitmap(b); });
            } catch (Exception ignored) { }
        }).start();
    }

    private void galeria() {
        Intent i;
        if (Build.VERSION.SDK_INT >= 33) {
            i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 20);
        } else {
            i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        try { startActivityForResult(i, GALERIA); }
        catch (Exception e) { Toast.makeText(this, "A galériát nem tudom megnyitni.", Toast.LENGTH_SHORT).show(); }
    }

    @Override
    protected void onActivityResult(int k, int r, Intent data) {
        super.onActivityResult(k, r, data);
        if (k != GALERIA || r != RESULT_OK || data == null) return;
        List<Uri> uk = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uk.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uk.add(data.getData());
        }
        if (uk.isEmpty()) return;
        new Thread(() -> {
            for (Uri u : uk) {
                try { String fid = Fotok.hozzaad(this, u); runOnUiThread(() -> fidek.add(fid)); } catch (Exception ignored) { }
            }
            runOnUiThread(this::kesz); // a galériából választás után vissza a jegyzetbe
        }).start();
    }
}
