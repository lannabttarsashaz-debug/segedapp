package hu.lanna.seged;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.List;

/** Kezdőképernyő-widget: + gomb új jegyzethez, alatta a 3 legutóbbi jegyzet. */
public class JegyzetWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        frissit(c);
    }

    static void frissit(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, JegyzetWidget.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget);
        int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;

        Intent uj = new Intent(c, SzerkesztoActivity.class).setAction("hu.lanna.seged.UJ_JEGYZET")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        r.setOnClickPendingIntent(R.id.w_uj, PendingIntent.getActivity(c, 100, uj, f));
        Intent lista = new Intent(c, JegyzetekActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        r.setOnClickPendingIntent(R.id.w_cim, PendingIntent.getActivity(c, 101, lista, f));

        List<JSONObject> l = Tar.lathatok(c);
        int[] sorok = {R.id.w_s1, R.id.w_s2, R.id.w_s3};
        for (int i = 0; i < sorok.length; i++) {
            if (i < l.size()) {
                JSONObject j = l.get(i);
                String haz = j.optString("haz");
                r.setTextViewText(sorok[i], "• " + Tar.cim(j.optString("szoveg")) + (haz.isEmpty() ? "" : "  (" + haz + ")"));
                r.setViewVisibility(sorok[i], View.VISIBLE);
                Intent n = new Intent(c, SzerkesztoActivity.class).putExtra("lid", j.optString("lid"))
                        .setAction("hu.lanna.seged.NYIT." + i)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                r.setOnClickPendingIntent(sorok[i], PendingIntent.getActivity(c, 110 + i, n, f));
            } else {
                r.setViewVisibility(sorok[i], View.GONE);
            }
        }
        m.updateAppWidget(ids, r);
    }
}
