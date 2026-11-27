package local.tv.quranidle;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;

final class PrayerGuard {
    static final String CHANGED = "local.tv.quranidle.GUARD_CHANGED";
    private static final int STREAM = AudioManager.STREAM_MUSIC;
    private static final int LOCKED_VOLUME = 7;

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("prayer_guard", 0);
    }

    static boolean active(Context context) {
        return preferences(context).getLong("until", 0) > System.currentTimeMillis();
    }

    static void begin(Context context, long until) {
        SharedPreferences prefs = preferences(context);
        if (prefs.getLong("until", 0) == until) {
            enforce(context);
            return;
        }
        AudioManager audio = context.getSystemService(AudioManager.class);
        SharedPreferences.Editor edit = prefs.edit();
        if (!prefs.getBoolean("saved", false)) {
            edit.putBoolean("saved", true)
                .putBoolean("muted", audio.isStreamMute(STREAM))
                .putInt("volume", audio.getStreamVolume(STREAM));
        }
        edit.putLong("until", until).commit();
        enforce(context);
        notifyChanged(context);
    }

    static void enforce(Context context) {
        if (!active(context)) return;
        AudioManager audio = context.getSystemService(AudioManager.class);
        int target = Math.min(LOCKED_VOLUME, audio.getStreamMaxVolume(STREAM));
        if (audio.isStreamMute(STREAM)) audio.adjustStreamVolume(STREAM, AudioManager.ADJUST_UNMUTE, 0);
        if (audio.getStreamVolume(STREAM) != target) audio.setStreamVolume(STREAM, target, 0);
    }

    static void end(Context context) {
        SharedPreferences prefs = preferences(context);
        if (!prefs.getBoolean("saved", false)) return;
        int volume = prefs.getInt("volume", -1);
        boolean muted = prefs.getBoolean("muted", false);
        prefs.edit().clear().commit();
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (volume >= 0) audio.setStreamVolume(STREAM, Math.min(volume, 20), 0);
        audio.adjustStreamVolume(STREAM, muted ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0);
        notifyChanged(context);
    }

    private static void notifyChanged(Context context) {
        context.sendBroadcast(new Intent(CHANGED).setPackage(context.getPackageName()));
    }
}
