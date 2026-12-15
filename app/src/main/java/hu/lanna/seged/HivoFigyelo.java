package hu.lanna.seged;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.TelephonyManager;

/** Bejövő hívásnál a hívókártya megjelenik, a hívás végén eltűnik (Kira 2026-12-15). */
public class HivoFigyelo extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String allapot = i.getStringExtra(TelephonyManager.EXTRA_STATE);
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(allapot)) {
            @SuppressWarnings("deprecation") String szam = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
            if (szam != null && !szam.isEmpty()) HivoKartya.mutat(c.getApplicationContext(), szam);
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(allapot)) {
            HivoKartya.elrejt(c.getApplicationContext());
        }
    }
}
