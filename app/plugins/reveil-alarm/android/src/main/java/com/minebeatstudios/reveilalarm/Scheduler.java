package com.minebeatstudios.reveilalarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;

/** Programme les réveils avec AlarmManager.setAlarmClock : exacts, même en veille profonde. */
final class Scheduler {
    static final String EXTRA_ID = "reveilAlarmId";
    static final String EXTRA_LABEL = "reveilAlarmLabel";

    private static PendingIntent fireIntent(Context c, String id, String label, int flags) {
        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("com.minebeatstudios.reveilalarm.FIRE." + id);
        i.putExtra(EXTRA_ID, id);
        i.putExtra(EXTRA_LABEL, label);
        return PendingIntent.getBroadcast(c, id.hashCode(), i, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent openApp(Context c, String id, int code) {
        Intent launch = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (launch == null) launch = new Intent();
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if (id != null) launch.putExtra(EXTRA_ID, id);
        return PendingIntent.getActivity(c, code, launch, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Remplace tous les réveils programmés par la nouvelle liste. */
    static void scheduleAll(Context c, JSONArray alarms) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        JSONArray old = Store.loadAlarms(c);
        for (int k = 0; k < old.length(); k++) {
            JSONObject o = old.optJSONObject(k);
            if (o == null) continue;
            PendingIntent pi = fireIntent(c, o.optString("id"), o.optString("label"), PendingIntent.FLAG_UPDATE_CURRENT);
            am.cancel(pi);
        }
        long now = System.currentTimeMillis();
        JSONArray kept = new JSONArray();
        for (int k = 0; k < alarms.length(); k++) {
            JSONObject o = alarms.optJSONObject(k);
            if (o == null) continue;
            long at = o.optLong("at", 0);
            if (at <= now) continue;
            String id = o.optString("id");
            String label = o.optString("label", "Réveil");
            PendingIntent fire = fireIntent(c, id, label, PendingIntent.FLAG_UPDATE_CURRENT);
            try {
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, openApp(c, null, 1)), fire);
                kept.put(o);
            } catch (SecurityException e) {
                // Permission d'alarme exacte refusée : on tente une alarme presque exacte.
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire);
                kept.put(o);
            }
        }
        Store.saveAlarms(c, kept);
    }
}
