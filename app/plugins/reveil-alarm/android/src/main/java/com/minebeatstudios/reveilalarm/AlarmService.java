package com.minebeatstudios.reveilalarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

/**
 * Sonne sur le canal « alarme » d'Android : il passe même en mode silencieux ou « ne pas déranger ».
 * Le son natif sert de garantie : la page l'arrête dès que sa radio, sa télé ou sa sonnerie joue.
 */
public class AlarmService extends Service {
    static final String CHANNEL = "reveil_alarme";
    static final String ACTION_STOP = "com.minebeatstudios.reveilalarm.STOP";
    static final String ACTION_QUIET = "com.minebeatstudios.reveilalarm.QUIET";
    private static final int NOTIF_ID = 4242;
    private MediaPlayer player;
    private PowerManager.WakeLock wake;

    static void start(Context c, String id, String label) {
        Intent i = new Intent(c, AlarmService.class);
        i.putExtra(Scheduler.EXTRA_ID, id);
        i.putExtra(Scheduler.EXTRA_LABEL, label);
        ContextCompat.startForegroundService(c, i);
    }

    static void send(Context c, String action) {
        Intent i = new Intent(c, AlarmService.class);
        i.setAction(action);
        try { c.startService(i); } catch (Exception ignored) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            stopSound();
            Store.clearLaunch(this);
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_QUIET.equals(action)) {
            stopSound();
            return START_NOT_STICKY;
        }
        String id = intent != null ? intent.getStringExtra(Scheduler.EXTRA_ID) : null;
        String label = intent != null ? intent.getStringExtra(Scheduler.EXTRA_LABEL) : null;
        if (label == null || label.isEmpty()) label = "Réveil";
        Notification n = buildNotification(id, label);
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, n);
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && wake == null) {
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reveil:alarme");
            wake.acquire(30 * 60 * 1000L);
        }
        startSound();
        // Ouvre l'app tout de suite (elle s'affiche par-dessus l'écran verrouillé).
        try { Scheduler.openApp(this, id, 2).send(); } catch (Exception ignored) { }
        return START_NOT_STICKY;
    }

    private Notification buildNotification(String id, String label) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Réveils", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Le réveil qui sonne");
            ch.setSound(null, null);
            ch.setBypassDnd(true);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = Scheduler.openApp(this, id, 3);
        Intent stop = new Intent(this, AlarmService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 5, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(label)
                .setContentText("C'est l'heure de se réveiller")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setContentIntent(open)
                .setFullScreenIntent(open, true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Arrêter", stopPi)
                .build();
    }

    private void startSound() {
        if (player != null) return;
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setDataSource(this, android.net.Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.alarm_backup));
            player.setLooping(true);
            player.prepare();
            player.start();
        } catch (Exception e) {
            player = null;
        }
    }

    private void stopSound() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
    }

    @Override
    public void onDestroy() {
        stopSound();
        if (wake != null && wake.isHeld()) wake.release();
        wake = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
