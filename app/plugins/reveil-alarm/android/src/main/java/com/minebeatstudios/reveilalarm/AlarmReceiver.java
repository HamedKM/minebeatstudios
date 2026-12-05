package com.minebeatstudios.reveilalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** L'heure est venue : on lance le service qui sonne et ouvre l'app par-dessus l'écran verrouillé. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String id = intent.getStringExtra(Scheduler.EXTRA_ID);
        String label = intent.getStringExtra(Scheduler.EXTRA_LABEL);
        if (id == null) return;
        Store.setLaunch(context, id);
        AlarmService.start(context, id, label);
        ReveilAlarmPlugin.notifyFired(id);
    }
}
