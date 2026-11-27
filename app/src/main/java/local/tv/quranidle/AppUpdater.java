package local.tv.quranidle;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;

final class AppUpdater {
    private static final String ROOT = "https://raw.githubusercontent.com/abuazam1/tv-prayer-companion/main/updates/";
    private static final int MAX_APK = 32 * 1024 * 1024;
    private final Activity activity;
    private final Button button;
    private final TextView status;
    private final android.widget.ProgressBar progress;
    private File pending;
    private boolean busy;

    AppUpdater(Activity activity, Button button, TextView status, android.widget.ProgressBar progress) {
        this.activity = activity;
        this.button = button;
        this.status = status;
        this.progress = progress;
    }

    void check() {
        if (busy) return;
        busy = true;
        activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        button.setEnabled(false);
        progress.setVisibility(android.view.View.VISIBLE);
        status.setText("جارٍ البحث عن تحديث…");
        new Thread(() -> {
            try {
                JSONObject manifest = new JSONObject(new String(download("latest.json", 32768), "UTF-8"));
                PackageInfo current = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                long version = manifest.getLong("versionCode");
                if (version <= current.getLongVersionCode()) {
                    show("التطبيق محدّث — الإصدار " + current.versionName);
                    return;
                }
                String file = manifest.getString("file");
                if (!file.matches("companion-[0-9]+[.]apk")) throw new IOException("Invalid file");
                String expected = manifest.getString("sha256");
                show("جارٍ تنزيل التحديث…");
                byte[] apk = download(file, MAX_APK);
                if (!hex(MessageDigest.getInstance("SHA-256").digest(apk)).equalsIgnoreCase(expected)) {
                    throw new IOException("Checksum mismatch");
                }
                File target = new File(activity.getCacheDir(), "update.apk");
                try (FileOutputStream output = new FileOutputStream(target)) { output.write(apk); }
                validate(target, version);
                activity.runOnUiThread(() -> {
                    if (activity.isDestroyed()) return;
                    pending = target;
                    install();
                });
            } catch (Exception error) {
                show("تعذّر التحديث. تحقق من الإنترنت وحاول مجددًا.");
                android.util.Log.w("CompanionUpdate", "update-failed", error);
            } finally {
                activity.runOnUiThread(() -> { busy = false; activity.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); button.setEnabled(true); progress.setVisibility(android.view.View.INVISIBLE); });
            }
        }, "CompanionUpdate").start();
    }

    private byte[] download(String file, int limit) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(ROOT + file).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("Cache-Control", "no-cache");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("HTTP " + connection.getResponseCode());
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > limit) throw new IOException("File too large");
                    output.write(buffer, 0, count);
                }
                return output.toByteArray();
            }
        } finally { connection.disconnect(); }
    }

    private void validate(File file, long expectedVersion) throws Exception {
        PackageManager manager = activity.getPackageManager();
        PackageInfo update = manager.getPackageArchiveInfo(file.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
        PackageInfo installed = manager.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (update == null || !activity.getPackageName().equals(update.packageName)
                || update.getLongVersionCode() != expectedVersion
                || update.getLongVersionCode() <= installed.getLongVersionCode()) {
            throw new IOException("Invalid package version");
        }
        Signature[] a = update.signingInfo.getApkContentsSigners();
        Signature[] b = installed.signingInfo.getApkContentsSigners();
        if (!Arrays.equals(a, b)) throw new IOException("Signature mismatch");
    }

    void resume() {
        if (pending != null && activity.getPackageManager().canRequestPackageInstalls()) install();
    }

    private void install() {
        try {
            if (!activity.getPackageManager().canRequestPackageInstalls()) {
                status.setText("اسمح بتثبيت تحديثات هذا التطبيق، ثم ارجع لإكمال التثبيت.");
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
                return;
            }
            File file = pending;
            if (file == null) return;
            PackageInfo info = activity.getPackageManager().getPackageArchiveInfo(file.getPath(), 0);
            if (info == null) throw new IOException("Missing package");
            validate(file, info.getLongVersionCode());
            Intent install = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse("content://" + activity.getPackageName() + ".updates/update.apk"),
                    "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(install);
            pending = null;
            status.setText("أكمل التثبيت من نافذة أندرويد.");
        } catch (Exception error) {
            status.setText("تعذّر فتح التثبيت. اضغط تحديث التطبيق للمحاولة مجددًا.");
        }
    }

    private void show(String text) {
        activity.runOnUiThread(() -> { if (!activity.isDestroyed()) status.setText(text); });
    }

    private static String hex(byte[] bytes) {
        StringBuilder value = new StringBuilder();
        for (byte item : bytes) value.append(String.format(java.util.Locale.ROOT, "%02x", item & 255));
        return value.toString();
    }
}
