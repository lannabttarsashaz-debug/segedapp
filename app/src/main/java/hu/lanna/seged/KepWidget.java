package hu.lanna.seged;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Egyképes kezdőképernyő-widgetek (Kira saját képei): rábökve megnyílik a képernyő. */
public abstract class KepWidget extends AppWidgetProvider {
    abstract int elrendezes();
    abstract Class<?> hova();
    abstract int kod();

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        RemoteViews r = new RemoteViews(c.getPackageName(), elrendezes());
        Intent i = new Intent(c, hova()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        r.setOnClickPendingIntent(R.id.w_kep, PendingIntent.getActivity(c, kod(), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(ids, r);
    }

    /**
     * Minden képes widget koppintását újra beállítja. App-frissítés után a régi beállítás elveszhet, és akkor a
     * widget csak „megnyitja az appot” (főoldal / ahol éppen állt) — Kira 2026-12-16. Frissítéskor és app-nyitáskor fut.
     */
    static void mindFrissit(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (KepWidget w : new KepWidget[]{new UjJegyzet(), new Tulajdonosok(), new Szamlafoto()}) {
            try {
                int[] ids = m.getAppWidgetIds(new ComponentName(c, w.getClass()));
                if (ids != null && ids.length > 0) w.onUpdate(c, m, ids);
            } catch (Exception ignored) { }
        }
        try { JegyzetWidget.frissit(c); } catch (Exception ignored) { }
    }

    /** Új jegyzet: üres jegyzet írásra. */
    public static class UjJegyzet extends KepWidget {
        @Override int elrendezes() { return R.layout.widget_kep_jegyzet; }
        @Override Class<?> hova() { return SzerkesztoActivity.class; }
        @Override int kod() { return 200; }
    }

    /** Tulajdonosi adatok. */
    public static class Tulajdonosok extends KepWidget {
        @Override int elrendezes() { return R.layout.widget_kep_tulajdonos; }
        @Override Class<?> hova() { return TulajdonosokActivity.class; }
        @Override int kod() { return 202; }
    }

    /** Számlafotó. */
    public static class Szamlafoto extends KepWidget {
        @Override int elrendezes() { return R.layout.widget_kep_szamla; }
        @Override Class<?> hova() { return SzamlaActivity.class; }
        @Override int kod() { return 201; }
    }
}
