package hu.lanna.seged;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Reggeli lap (Kira 2026-12-17): éjfél után az első telefonfeloldáskor teljes képernyőn feljön a nap
 * (ReggelActivity). A feloldást az Android csak futó alkalmazásnak jelzi, ezért ez egy halk, állandó
 * értesítéssel futó szolgáltatás. Kira: "meglátjuk mennyire zavar" — ha zavar, ki lehet venni.
 */
public class ReggelSzolgalat extends Service {
    private static final String CSATORNA = "reggeli_lap";
    private BroadcastReceiver figyelo;

    static void indit(Context c) {
        try { c.startForegroundService(new Intent(c, ReggelSzolgalat.class)); } catch (Exception ignored) { }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CSATORNA, "Reggeli lap", NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, CSATORNA)
                .setSmallIcon(R.drawable.ikon)
                .setContentTitle("Reggeli lap")
                .setOngoing(true)
                .build();
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(1701, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1701, n);
        } catch (Exception e) { stopSelf(); return; }
        figyelo = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { feloldva(c); }
        };
        registerReceiver(figyelo, new IntentFilter(Intent.ACTION_USER_PRESENT));
    }

    /** Ma még nem volt reggeli lap → most jön (a nap éjfélkor vált). */
    static void feloldva(Context c) {
        String ma = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
        android.content.SharedPreferences p = c.getSharedPreferences("reggel", MODE_PRIVATE);
        if (ma.equals(p.getString("utolso", ""))) return;
        p.edit().putString("utolso", ma).apply();
        try {
            c.startActivity(new Intent(c, ReggelActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY));
        } catch (Exception ignored) { }
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }

    @Override
    public void onDestroy() {
        if (figyelo != null) try { unregisterReceiver(figyelo); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
