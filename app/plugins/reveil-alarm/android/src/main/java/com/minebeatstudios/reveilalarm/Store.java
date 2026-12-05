package com.minebeatstudios.reveilalarm;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;

/** Petite mémoire du module : les réveils programmés et le réveil qui vient de sonner. */
final class Store {
    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("reveil_alarm", Context.MODE_PRIVATE);
    }
    static void saveAlarms(Context c, JSONArray a) { p(c).edit().putString("alarms", a.toString()).apply(); }
    static JSONArray loadAlarms(Context c) {
        try { return new JSONArray(p(c).getString("alarms", "[]")); } catch (Exception e) { return new JSONArray(); }
    }
    static void setLaunch(Context c, String id) { p(c).edit().putString("launch", id).apply(); }
    static String peekLaunch(Context c) { return p(c).getString("launch", null); }
    static void clearLaunch(Context c) { p(c).edit().remove("launch").apply(); }
}
