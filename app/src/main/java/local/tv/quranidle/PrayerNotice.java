package local.tv.quranidle;
import android.app.*;import android.content.*;import android.graphics.Color;import android.graphics.PixelFormat;import android.graphics.drawable.GradientDrawable;import android.os.*;import android.provider.Settings;import android.view.*;import android.widget.*;import android.util.Log;import org.json.*;import java.time.*;import java.time.format.DateTimeFormatter;import java.util.Locale;
final class PrayerNotice {
 private final AdhanPlayer adhanPlayer;private final Service c;private final Handler h=new Handler(Looper.getMainLooper());private final android.content.SharedPreferences prefs;private final AlarmManager alarms;private final PendingIntent alarm;private final WindowManager wm;private TextView banner;private boolean fetching,closed,preview;private String loadedDay="";
 private static final ZoneId Z=ZoneId.of("Asia/Riyadh");private static final long OFFSET=7*60000L,LENGTH=20*60000L;private static final String[] KEYS={"Fajr","Dhuhr","Asr","Maghrib","Isha"};
 private final BroadcastReceiver changed=new BroadcastReceiver(){public void onReceive(Context x,Intent i){refresh();check();}};
 private final Runnable checkBoundary = this::check;
 private final Runnable refreshTick=new Runnable(){public void run(){refresh();check();h.postDelayed(this,3600000);}};
 PrayerNotice(Service service){c=service;adhanPlayer=new AdhanPlayer(service);prefs=c.getSharedPreferences("prayers",0);alarms=c.getSystemService(AlarmManager.class);wm=c.getSystemService(WindowManager.class);alarm=PendingIntent.getBroadcast(c,41,new Intent(c,PrayerAlarmReceiver.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_TIME_CHANGED);f.addAction(Intent.ACTION_TIMEZONE_CHANGED);f.addAction(Intent.ACTION_DATE_CHANGED);c.registerReceiver(changed,f,Context.RECEIVER_EXPORTED);h.post(refreshTick);}
 void refresh(){if(closed)return;String day=LocalDate.now(Z).toString();if(fetching||day.equals(loadedDay))return;fetching=true;new Thread(()->{boolean ok=true;for(int n=0;n<2;n++){LocalDate d=LocalDate.now(Z).plusDays(n);String k=d.toString();if(prefs.contains(k))continue;java.net.HttpURLConnection net=null;try{String date=d.format(DateTimeFormatter.ofPattern("dd-MM-yyyy",Locale.ROOT));net=(java.net.HttpURLConnection)new java.net.URL("https://api.aladhan.com/v1/timings/"+date+"?latitude=26.3260&longitude=43.9750&method=4&timezonestring=Asia%2FRiyadh").openConnection();net.setConnectTimeout(10000);net.setReadTimeout(10000);String body;try(java.io.InputStream in=net.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[4096];for(int r;(r=in.read(b))>0;)out.write(b,0,r);body=out.toString("UTF-8");}JSONObject t=new JSONObject(body).getJSONObject("data").getJSONObject("timings");for(String key:KEYS)LocalTime.parse(t.getString(key).substring(0,5));prefs.edit().putString(k,t.toString()).apply();}catch(Exception e){ok=false;Log.w("PrayerNotice","fetch-failed-"+e.getClass().getSimpleName());}finally{if(net!=null)net.disconnect();}}final boolean success=ok;h.post(()->{if(closed)return;fetching=false;if(success)loadedDay=day;else h.postDelayed(this::refresh,60000);Log.i("PrayerNotice","times-ready="+success);check();});},"PrayerTimesFetch").start();}
 void check(){h.removeCallbacks(checkBoundary);if(closed||preview)return;long now=System.currentTimeMillis(),next=Long.MAX_VALUE,end=0;for(int n=-1;n<=1;n++){LocalDate day=LocalDate.now(Z).plusDays(n);try{JSONObject t=new JSONObject(prefs.getString(day.toString(),"{}"));for(String key:KEYS){LocalTime time=LocalTime.parse(t.getString(key).substring(0,5));long adhan=day.atTime(time).atZone(Z).toInstant().toEpochMilli();if(adhan>now)next=Math.min(next,adhan);if(now>=adhan&&now<adhan+120000&&prefs.getLong("last_adhan",0)!=adhan){prefs.edit().putLong("last_adhan",adhan).apply();playAdhan("Fajr".equals(key),false);}long start=adhan+OFFSET;long finish=start+LENGTH;if(now>=start&&now<finish)end=Math.max(end,finish);if(start>now)next=Math.min(next,start);if(finish>now)next=Math.min(next,finish);}}catch(Exception ignored){}}
 if(end>now){show(end);Log.i("PrayerNotice","notice-active-until-"+end);}else hide();alarms.cancel(alarm);if(next<Long.MAX_VALUE){try{if(alarms.canScheduleExactAlarms())alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm);else{alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm);Log.w("PrayerNotice","exact-alarm-not-granted");}}catch(Exception e){Log.w("PrayerNotice","alarm-failed");}Log.i("PrayerNotice","next-boundary-"+next);}if(end>now)h.postDelayed(checkBoundary,Math.min(60000,end-now));}
 private boolean liveOpened;
 private int liveRequest;
 private final Runnable enforceVolume = new Runnable() {
     @Override public void run() {
         if (!PrayerGuard.active(c)) return;
         PrayerGuard.enforce(c);
         h.postDelayed(this, 250);
     }
 };
 private void show(long until) {
     if (banner != null) {
         PrayerGuard.begin(c, until);
         return;
     }
     if (!Settings.canDrawOverlays(c)) {
         hide();
         return;
     }
     TextView message = new TextView(c);
     message.setText("وقت الصلاة الآن");
     message.setTextDirection(View.TEXT_DIRECTION_RTL);
     message.setTextColor(Color.WHITE);
     message.setTextSize(34);
     message.setLetterSpacing(0);
     message.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
     message.setGravity(Gravity.CENTER);
     message.setPadding(dp(24), dp(12), dp(24), dp(12));
     message.setBackgroundColor(0xEE153C31);
     WindowManager.LayoutParams params = new WindowManager.LayoutParams(
         WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
         WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
         WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
             | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
     params.gravity = Gravity.BOTTOM;
     try {
         wm.addView(message, params);
         banner = message;
         ((IdleService) c).yieldRecitationForPrayer();
         if (adhanPlayer.isActive()) adhanPlayer.stop();
         PrayerGuard.begin(c, until);
         Log.i("PrayerNotice", "banner-visible");
     } catch (Exception error) {
         Log.e("PrayerNotice", "overlay-failed", error);
         hide();
         return;
     }
     h.removeCallbacks(enforceVolume);
     h.post(enforceVolume);
     openLive();
 }

 private void openLive() {
     int request = ++liveRequest;
     new Thread(() -> {
         String liveUrl = resolveLiveUrl();
         h.post(() -> {
             if (!closed && banner != null && request == liveRequest && PrayerGuard.active(c)) {
                 launchLive(liveUrl);
             }
         });
     }, "MakkahLiveLookup").start();
 }

 private String resolveLiveUrl() {
     String channel = "https://www.youtube.com/@SaudiQuranTv/live";
     java.net.HttpURLConnection connection = null;
     try {
         connection = (java.net.HttpURLConnection) new java.net.URL(channel).openConnection();
         connection.setConnectTimeout(5000);
         connection.setReadTimeout(5000);
         try (java.io.InputStream input = connection.getInputStream()) {
             java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
             byte[] chunk = new byte[8192];
             int remaining = 196608;
             while (remaining > 0) {
                 int length = input.read(chunk, 0, Math.min(chunk.length, remaining));
                 if (length < 0) break;
                 buffer.write(chunk, 0, length);
                 remaining -= length;
             }
             byte[] prefix = buffer.toByteArray();
             String html = new String(prefix, java.nio.charset.StandardCharsets.UTF_8);
             java.util.regex.Matcher match = java.util.regex.Pattern.compile(
                 "<link rel=\"canonical\" href=\"https://www.youtube.com/watch[?]v=([A-Za-z0-9_-]{11})\"")
                 .matcher(html);
             if (match.find()) return "https://www.youtube.com/watch?v=" + match.group(1);
         }
     } catch (java.io.IOException error) {
         Log.w("PrayerNotice", "live-lookup-failed", error);
     } finally {
         if (connection != null) connection.disconnect();
     }
     return "https://www.youtube.com/watch?v=IsJTAdC3-Jw";
 }

 private void launchLive(String url) {
     Intent view = new Intent(Intent.ACTION_VIEW,
         android.net.Uri.parse(url))
         .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
     for (String app : new String[]{"io.gh.reisxd.tizentube.cobalt", "com.google.android.youtube.tv"}) {
         try {
             c.startActivity(view.setPackage(app));
             liveOpened = true;
             Log.i("PrayerNotice", "live-open-requested-" + app);
             return;
         } catch (ActivityNotFoundException | SecurityException error) {
             Log.w("PrayerNotice", "live-open-failed-" + app, error);
         }
     }
 }

 private void hide() {
     liveRequest++;
     h.removeCallbacks(enforceVolume);
     if (banner != null) {
         wm.removeView(banner);
         banner = null;
         Log.i("PrayerNotice", "banner-hidden");
     }
     if (liveOpened) {
         liveOpened = false;
         try {
             c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                 .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
         } catch (ActivityNotFoundException | SecurityException error) {
             Log.w("PrayerNotice", "return-home-failed", error);
         }
     }
     PrayerGuard.end(c);
 }
 void preview(){if(PrayerGuard.active(c))return;preview=true;show(System.currentTimeMillis()+30000);Log.i("PrayerNotice","preview-30-seconds");h.postDelayed(()->{preview=false;hide();check();},30000);}
 private int dp(int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 boolean isAdhanActive() { return adhanPlayer.isActive(); }
 private void playAdhan(boolean fajr, boolean test) {
     if (adhanPlayer.isActive() || PrayerGuard.active(c)) return;
     ((IdleService) c).yieldRecitationForPrayer();
     adhanPlayer.play(fajr, test);
 }
 void testAdhan(){playAdhan(false,true);}
 void close(){adhanPlayer.close();closed=true;h.removeCallbacksAndMessages(null);hide();alarms.cancel(alarm);c.unregisterReceiver(changed);}
}


