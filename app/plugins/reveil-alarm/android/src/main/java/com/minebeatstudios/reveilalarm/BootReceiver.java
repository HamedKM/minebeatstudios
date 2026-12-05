package com.minebeatstudios.reveilalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Après un redémarrage du téléphone, les réveils doivent être reprogrammés. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Scheduler.scheduleAll(context, Store.loadAlarms(context));
    }
}
