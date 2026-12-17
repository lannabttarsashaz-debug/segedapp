package hu.lanna.seged;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Bekapcsoláskor és frissítés után újra beállítja a háttérmunkát és a widgetek koppintását. */
public class Indulaskor extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        SzinkronJob.utemez(c);
        KepWidget.mindFrissit(c);
        ReggelSzolgalat.indit(c);
    }
}
