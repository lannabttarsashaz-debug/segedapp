package hu.lanna.seged;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.provider.MediaStore;

/**
 * Háttérmunka: jegyzetek feltöltése, letöltése, új hangfelvételek feltöltése.
 * Három időzítés: 15 percenként; amikor új hangfájl kerül a telefonra; és azonnal, ha a telefonon változott valami.
 */
public class SzinkronJob extends JobService {
    static final int RENDSZERES = 1, FELVETEL = 2, AZONNAL = 3;

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            boolean ujra = false;
            try { Szinkron.futtat(this); } catch (Exception e) { ujra = true; }
            try { Felvetelek.futtat(this); } catch (Exception e) { ujra = true; }
            try { Szamlak.felkuld(this); } catch (Exception e) { ujra = true; }
            if (params.getJobId() == FELVETEL) felvetelFigyelo(this);
            jobFinished(params, ujra && params.getJobId() == AZONNAL);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    static void utemez(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js.getPendingJob(RENDSZERES) == null) {
            js.schedule(new JobInfo.Builder(RENDSZERES, new ComponentName(c, SzinkronJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(15 * 60 * 1000L)
                    .setPersisted(true)
                    .build());
        }
        felvetelFigyelo(c);
    }

    // Akkor fut, amikor a telefon hangfájljai közé új kerül (pl. az óráról átjött felvétel).
    static void felvetelFigyelo(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        js.schedule(new JobInfo.Builder(FELVETEL, new ComponentName(c, SzinkronJob.class))
                .addTriggerContentUri(new JobInfo.TriggerContentUri(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                .setTriggerContentUpdateDelay(10000)
                .setTriggerContentMaxDelay(60000)
                .build());
    }

    /** Most rögtön, amint van net (pl. jegyzetírás után). */
    static void most(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        js.schedule(new JobInfo.Builder(AZONNAL, new ComponentName(c, SzinkronJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(30000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build());
    }
}
