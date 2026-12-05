package com.minebeatstudios.reveilalarm;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.view.WindowManager;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import org.json.JSONArray;

/** Pont entre la page du réveil et Android. */
@CapacitorPlugin(name = "ReveilAlarm")
public class ReveilAlarmPlugin extends Plugin {
    private static ReveilAlarmPlugin instance;

    @Override
    public void load() {
        instance = this;
        Intent i = getActivity() != null ? getActivity().getIntent() : null;
        if (i != null && i.hasExtra(Scheduler.EXTRA_ID)) showOverLock(true);
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        if (intent != null && intent.hasExtra(Scheduler.EXTRA_ID)) {
            showOverLock(true);
            String id = intent.getStringExtra(Scheduler.EXTRA_ID);
            JSObject r = new JSObject();
            r.put("id", id);
            notifyListeners("alarmFired", r, true);
        }
    }

    static void notifyFired(String id) {
        ReveilAlarmPlugin p = instance;
        if (p == null) return;
        JSObject r = new JSObject();
        r.put("id", id);
        p.notifyListeners("alarmFired", r, true);
        p.showOverLock(true);
    }

    private void showOverLock(boolean on) {
        Activity a = getActivity();
        if (a == null) return;
        a.runOnUiThread(() -> {
            if (Build.VERSION.SDK_INT >= 27) {
                a.setShowWhenLocked(on);
                a.setTurnScreenOn(on);
            } else if (on) {
                a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            } else {
                a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            }
        });
    }

    @PluginMethod
    public void schedule(PluginCall call) {
        JSArray list = call.getArray("alarms", new JSArray());
        try {
            Scheduler.scheduleAll(getContext(), new JSONArray(list.toString()));
            call.resolve();
        } catch (Exception e) {
            call.reject("Programmation impossible : " + e.getMessage());
        }
    }

    @PluginMethod
    public void getLaunchAlarm(PluginCall call) {
        JSObject r = new JSObject();
        r.put("id", Store.peekLaunch(getContext()));
        call.resolve(r);
    }

    /** La page a pris le relais : on coupe le son natif mais l'alarme reste affichée. */
    @PluginMethod
    public void stopSound(PluginCall call) {
        AlarmService.send(getContext(), AlarmService.ACTION_QUIET);
        call.resolve();
    }

    /** « Je suis réveillé » : tout s'arrête. */
    @PluginMethod
    public void dismiss(PluginCall call) {
        AlarmService.send(getContext(), AlarmService.ACTION_STOP);
        Store.clearLaunch(getContext());
        showOverLock(false);
        call.resolve();
    }

    @PluginMethod
    public void askPermissions(PluginCall call) {
        Activity a = getActivity();
        if (a != null && Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(getContext(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(a, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4242);
        }
        call.resolve();
    }

    @PluginMethod
    public void keepAwake(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", true));
        Activity a = getActivity();
        if (a != null) a.runOnUiThread(() -> {
            if (on) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
        call.resolve();
    }

    /** Luminosité de l'écran pour l'app : de 0 à 1, ou -1 pour revenir au réglage du téléphone. */
    @PluginMethod
    public void setBrightness(PluginCall call) {
        Double level = call.getDouble("level", -1.0);
        Activity a = getActivity();
        if (a != null) a.runOnUiThread(() -> {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.screenBrightness = level == null || level < 0 ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : (float) Math.max(0.01, Math.min(1.0, level));
            a.getWindow().setAttributes(lp);
        });
        call.resolve();
    }

    /** Lampe torche : 0 = éteinte. Sur Android 13+, l'intensité est réglable quand le téléphone le permet. */
    @PluginMethod
    public void setTorch(PluginCall call) {
        double level = call.getDouble("level", 0.0);
        try {
            CameraManager cm = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
            String torchId = null;
            for (String cid : cm.getCameraIdList()) {
                Boolean has = cm.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(has)) { torchId = cid; break; }
            }
            if (torchId != null) {
                if (level <= 0) {
                    cm.setTorchMode(torchId, false);
                } else {
                    Integer max = Build.VERSION.SDK_INT >= 33 ? cm.getCameraCharacteristics(torchId).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) : null;
                    if (Build.VERSION.SDK_INT >= 33 && max != null && max > 1) {
                        cm.turnOnTorchWithStrengthLevel(torchId, Math.max(1, (int) Math.round(level * max)));
                    } else {
                        cm.setTorchMode(torchId, true);
                    }
                }
            }
        } catch (Exception ignored) { }
        call.resolve();
    }
}
