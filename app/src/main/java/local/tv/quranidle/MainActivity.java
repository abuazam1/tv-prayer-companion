package local.tv.quranidle;
import android.app.*;import android.content.*;import android.os.*;import android.widget.*;import android.view.*;
public class MainActivity extends Activity {
 private AppUpdater updater;
 public void onCreate(Bundle b){super.onCreate(b);LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(70,50,70,30);box.setGravity(Gravity.CENTER);TextView t=new TextView(this);t.setText("التلاوة وتنبيه الصلاة يعملان تلقائيًا\nسورة البقرة وقصار المفصل — ماهر المعيقلي\nتبدأ مع شاشة التوقف بعد ١٥ دقيقة من الخمول، وتتوقف عند استخدامها\nمستوى الصوت أثناء التلاوة لا يزيد على ٧\nالأذان تلقائيًا بصوت ٧\nتنبيه الصلاة: بعد الأذان بـ٧ دقائق لمدة ٢٠ دقيقة");t.setTextSize(25);t.setGravity(Gravity.CENTER);box.addView(t);
 Button update = new Button(this);
 update.setText("تحديث التطبيق");
 TextView status = new TextView(this);
 status.setTextSize(20);
 status.setGravity(Gravity.CENTER);
 status.setText("المصدر — abuazam1/tv-prayer-companion");
 box.addView(update);
 box.addView(status);
 updater = new AppUpdater(this, update, status);
 update.setOnClickListener(view -> updater.check());
 setContentView(box);
 handleLaunch(getIntent());
 }

 @Override protected void onResume() { super.onResume(); if (updater != null) updater.resume(); }

 @Override
 protected void onNewIntent(Intent intent) {
     super.onNewIntent(intent);
     setIntent(intent);
     handleLaunch(intent);
 }

 private void handleLaunch(Intent intent) {
     getSharedPreferences("state", 0).edit().putBoolean("enabled", true).apply();
     String action = "enable";
     if (intent.getBooleanExtra("adhan_test", false)) action = "adhan-test";
     else if (intent.getBooleanExtra("prayer_test", false)) action = "prayer-test";
     else if (intent.getBooleanExtra("test", false)) action = "test";
     startForegroundService(new Intent(this, IdleService.class).setAction(action));
 }
}
