package local.tv.quranidle;
import android.app.*;import android.content.*;import android.os.*;import android.widget.*;import android.view.*;
public class MainActivity extends Activity {
 private AppUpdater updater;
 private Button accessSetup;
 private TextView automaticStatus;
 @Override
 public void onCreate(Bundle savedState) {
     super.onCreate(savedState);
     AccessRecovery.restore(this);
     FrameLayout background = new FrameLayout(this);
     background.setBackground(new android.graphics.drawable.GradientDrawable(
         android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
         new int[]{0xFF253C34, 0xFF131C19, 0xFF0C1210}));
     background.setPadding(dp(48), dp(32), dp(48), dp(32));

     ScrollView scroll = new ScrollView(this);
     scroll.setFillViewport(true);
     scroll.setVerticalScrollBarEnabled(false);
     background.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
     FrameLayout stage = new FrameLayout(this);
     scroll.addView(stage, new ScrollView.LayoutParams(-1, -1));

     LinearLayout card = new LinearLayout(this);
     card.setOrientation(LinearLayout.VERTICAL);
     card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
     card.setPadding(dp(36), dp(28), dp(36), dp(28));
     card.setBackground(surface(0xFF202C26, 0xFF45564A, 22));
     int width = Math.min(dp(720), getResources().getDisplayMetrics().widthPixels - dp(96));
     stage.addView(card, new FrameLayout.LayoutParams(width, -2, Gravity.CENTER));

     TextView title = label("تحديث التطبيق", 30, 0xFFFFFDF6);
     title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
     card.addView(title);
     TextView subtitle = label("التلاوة وتنبيه الصلاة", 18, 0xFFC6BBA4);
     add(card, subtitle, 5);

     TextView version = label("الإصدار المثبّت  " + installedVersion(), 20, 0xFFD6AF6B);
     add(card, version, 24);
     TextView status = label("تحقق من توفر نسخة جديدة من مستودع أبوعزام.", 20, 0xFFFFFDF6);
     status.setMinHeight(dp(64));
     add(card, status, 14);

     ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
     progress.setIndeterminate(true);
     progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xFF8FE0B4));
     progress.setVisibility(View.INVISIBLE);
     card.addView(progress, new LinearLayout.LayoutParams(-1, dp(5)));

     Button update = new Button(this);
     update.setText("تحقق من التحديث");
     update.setTextSize(21);
     update.setAllCaps(false);
     update.setTextColor(0xFF10251A);
     update.setPadding(dp(22), dp(8), dp(22), dp(8));
     android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
     states.addState(new int[]{-android.R.attr.state_enabled}, surface(0xFF52635A, 0xFF52635A, 12));
     states.addState(new int[]{android.R.attr.state_focused}, surface(0xFFB7F3CE, 0xFFFFFFFF, 12));
     states.addState(new int[]{android.R.attr.state_pressed}, surface(0xFFB7F3CE, 0xFFFFFFFF, 12));
     states.addState(new int[]{}, surface(0xFF8FE0B4, 0xFF8FE0B4, 12));
     update.setBackground(states);
     LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(58));
     buttonParams.topMargin = dp(18);
     card.addView(update, buttonParams);

     TextView source = label("abuazam1 / tv-prayer-companion", 15, 0xFFC6BBA4);
     source.setTextDirection(View.TEXT_DIRECTION_LTR);
     add(card, source, 20);
     TextView automatic = label("التلاوة وتنبيه الصلاة يعملان تلقائيًا", 16, 0xFFC6BBA4);
     automaticStatus = automatic;
     add(card, automatic, 9);
     accessSetup = new Button(this);
     accessSetup.setText("إكمال إعداد الصوت والريموت");
     accessSetup.setTextSize(18);
     accessSetup.setOnClickListener(view ->
         startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)));
     add(card, accessSetup, 10);
     updateAccessStatus();

     updater = new AppUpdater(this, update, status, progress);
     update.setOnClickListener(view -> updater.check());
     setContentView(background);
     update.requestFocus();
     handleLaunch(getIntent());
 }

 private String installedVersion() {
     try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
     catch (android.content.pm.PackageManager.NameNotFoundException error) { return ""; }
 }

 private TextView label(String text, int size, int color) {
     TextView label = new TextView(this);
     label.setText(text);
     label.setTextSize(size);
     label.setTextColor(color);
     label.setGravity(Gravity.START);
     label.setTextDirection(View.TEXT_DIRECTION_RTL);
     label.setLetterSpacing(0);
     label.setLineSpacing(dp(3), 1.12f);
     return label;
 }

 private void add(LinearLayout parent, View child, int top) {
     LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
     params.topMargin = dp(top);
     parent.addView(child, params);
 }

 private android.graphics.drawable.GradientDrawable surface(int fill, int line, int radius) {
     android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
     shape.setColor(fill);
     shape.setCornerRadius(dp(radius));
     shape.setStroke(dp(1), line);
     return shape;
 }

 private int dp(int value) {
     return Math.round(value * getResources().getDisplayMetrics().density);
 }

 @Override protected void onResume() {
     super.onResume();
     AccessRecovery.restore(this);
     updateAccessStatus();
     if (updater != null) updater.resume();
 }

 private void updateAccessStatus() {
     if (accessSetup == null) return;
     String enabled = android.provider.Settings.Secure.getString(
         getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
     android.content.ComponentName component = new android.content.ComponentName(this, PrayerKeyService.class);
     boolean allowed = false;
     if (enabled != null) {
         for (String entry : enabled.split(":")) {
             if (component.equals(android.content.ComponentName.unflattenFromString(entry))) allowed = true;
         }
     }
     accessSetup.setVisibility(allowed ? View.GONE : View.VISIBLE);
     automaticStatus.setText(allowed
         ? "التلاوة وتنبيه الصلاة يعملان تلقائيًا"
         : "يلزم السماح بإمكانية الوصول لمنع أزرار الريموت أثناء الصلاة.");
 }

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
