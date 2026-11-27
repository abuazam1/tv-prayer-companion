package local.tv.quranidle;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/** Restores only this app's service while preserving all other enabled services. */
final class AccessRecovery {
    static void restore(Context context) {
        if (context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                != PackageManager.PERMISSION_GRANTED) return;
        try {
            ComponentName own = new ComponentName(context, PrayerKeyService.class);
            String existing = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            List<String> services = new ArrayList<>();
            boolean found = false;
            if (existing != null && !existing.isEmpty()) {
                for (String entry : existing.split(":")) {
                    if (entry.isEmpty()) continue;
                    services.add(entry);
                    if (own.equals(ComponentName.unflattenFromString(entry))) found = true;
                }
            }
            if (!found) {
                services.add(own.flattenToString());
                Settings.Secure.putString(context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, String.join(":", services));
            }
            if (Settings.Secure.getInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 0) {
                Settings.Secure.putInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            }
        } catch (SecurityException error) {
            Log.w("AccessRecovery", "System refused accessibility recovery", error);
        }
    }
}
