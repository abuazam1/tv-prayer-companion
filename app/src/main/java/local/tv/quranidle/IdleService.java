package local.tv.quranidle;
import android.app.*;import android.content.*;import android.media.*;import android.os.*;import android.database.ContentObserver;import android.provider.Settings;import android.util.Log;
public class IdleService extends Service {
 private static final String RECITATION_BASE =
     "https://cdn.mp3quran.net/audio/maher-muaiqly/r1/";
 private static final int BAQARAH = 2;
 private static final int FIRST_SHORT_SURAH = 93;
 private static final int LAST_SURAH = 114;
 private static IdleService instance;
 private long lastInteraction;
 private long lastIdleAttempt;
 private boolean idleCompleted;
 private final Handler idleHandler = new Handler(Looper.getMainLooper());
 private static final long IDLE_DELAY = 15 * 60 * 1000L;

 static void userActivity() {
     IdleService service = instance;
     if (service == null) return;
     service.idleHandler.post(() -> {
         service.lastInteraction = SystemClock.elapsedRealtime();
         service.idleCompleted = false;
         service.lastIdleAttempt = 0;
         if (service.session) service.stopAudio();
     });
 }

 private final Runnable idleWatch = new Runnable() {
     @Override public void run() {
         long now = SystemClock.elapsedRealtime();
         PowerManager power = getSystemService(PowerManager.class);
         if (power.isInteractive() && !session && !idleCompleted
                 && !PrayerGuard.active(IdleService.this)
                 && now - lastInteraction >= IDLE_DELAY
                 && now - lastIdleAttempt >= 60000 && !audio.isMusicActive()) {
             lastIdleAttempt = now;
             state("idle-timer-start");
             play(false);
         }
         idleHandler.postDelayed(this, 5000);
     }
 };

 private PrayerNotice prayerNotice;
 private Notification ongoingNotification;
 private final Handler h=new Handler(Looper.getMainLooper());private AudioManager audio;private MediaPlayer player;private AudioFocusRequest focus;private boolean ownFocus,session;private int previous=-1,applied=-1;private static final String TAG="QuranIdle";
 private void state(String s){Log.i(TAG,s);getSharedPreferences("state",0).edit().putString("last",s).putLong("at",System.currentTimeMillis()).apply();}
 private boolean dreaming;
 private boolean waitingForPrayer;
 private final BroadcastReceiver events = new BroadcastReceiver() {
     @Override public void onReceive(Context context, Intent intent) {
         String action = intent.getAction();
         if (Intent.ACTION_SCREEN_ON.equals(action)) {
             userActivity();
             return;
         }
         if (Intent.ACTION_DREAMING_STARTED.equals(action)) {
             dreaming = true;
             state("dream-start");
             if (PrayerGuard.active(IdleService.this)) {
                 waitingForPrayer = true;
             } else {
                 play(false);
             }
         } else {
             dreaming = false;
             lastInteraction = SystemClock.elapsedRealtime();
             idleCompleted = false;
             waitingForPrayer = false;
             state("dream-end-or-screen-off");
             stopAudio();
         }
     }
 };

 private final BroadcastReceiver prayerGuardChanges = new BroadcastReceiver() {
     @Override public void onReceive(Context context, Intent intent) {
         if (PrayerGuard.active(IdleService.this)) {
             yieldRecitationForPrayer();
         } else if (dreaming && waitingForPrayer) {
             waitingForPrayer = false;
             play(false);
         }
     }
 };

 void yieldRecitationForPrayer() {
     if (!session) return;
     waitingForPrayer = dreaming;
     stopAudio();
 }

 private final Handler volumeHandler = new Handler(Looper.getMainLooper());
 private final Runnable globalVolumeLimit = new Runnable() {
     @Override public void run() {
         cap();
         PrayerGuard.enforce(IdleService.this);
         volumeHandler.postDelayed(this, 250);
     }
 };
 private final ContentObserver volumeObserver=new ContentObserver(h){public void onChange(boolean self){cap();PrayerGuard.enforce(IdleService.this);}};
 private final Runnable limiter=new Runnable(){public void run(){if(session){cap();h.postDelayed(this,500);}}};
 public void onCreate(){super.onCreate();instance=this;lastInteraction=SystemClock.elapsedRealtime();audio=(AudioManager)getSystemService(AUDIO_SERVICE);NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("idle","التلاوة عند الخمول",NotificationManager.IMPORTANCE_LOW));Intent open=new Intent(this,MainActivity.class);Notification n=new Notification.Builder(this,"idle").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("التلاوة عند الخمول مفعّلة").setContentText("البقرة وقصار المفصل — ماهر المعيقلي").setOngoing(true).setContentIntent(PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE)).build();ongoingNotification=n;startForeground(1,ongoingNotification);AccessRecovery.restore(this);
 IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_DREAMING_STARTED);f.addAction(Intent.ACTION_DREAMING_STOPPED);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_SCREEN_ON);registerReceiver(events,f,Context.RECEIVER_EXPORTED);registerReceiver(prayerGuardChanges,new IntentFilter(PrayerGuard.CHANGED),Context.RECEIVER_NOT_EXPORTED);getContentResolver().registerContentObserver(Settings.System.CONTENT_URI,true,volumeObserver);volumeHandler.post(globalVolumeLimit);idleHandler.post(idleWatch);state("armed");prayerNotice=new PrayerNotice(this);prayerNotice.refresh();}
 public int onStartCommand(Intent i,int flags,int id){startForeground(1,ongoingNotification);getSharedPreferences("state",0).edit().putBoolean("enabled",true).apply();if(i!=null&&"test".equals(i.getAction()))play(true);if(prayerNotice!=null)prayerNotice.check();if(i!=null&&"adhan-test".equals(i.getAction())&&prayerNotice!=null)prayerNotice.testAdhan();if(i!=null&&"prayer-test".equals(i.getAction())&&prayerNotice!=null)prayerNotice.preview();return START_STICKY;}
 private void cap() {
     int limit = session ? 7 : 20;
     int maximum = Math.min(limit, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
     if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) > maximum) {
         audio.setStreamVolume(AudioManager.STREAM_MUSIC, maximum, 0);
         if (session) applied = maximum;
     }
 }
 private void play(boolean test){if(PrayerGuard.active(this))return;if(session)return;if(audio.isMusicActive()){state("skipped-existing-media");return;}session=true;previous=audio.getStreamVolume(AudioManager.STREAM_MUSIC);applied=Math.min(previous,Math.min(7,audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)));audio.setStreamVolume(AudioManager.STREAM_MUSIC,applied,0);
 AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{if(change==AudioManager.AUDIOFOCUS_LOSS||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)stopAudio();}).build();ownFocus=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;if(!ownFocus){state("no-audio-focus");stopAudio();return;}
 h.post(limiter);
 if(test)h.postDelayed(this::stopAudio,20000);
 playSurah(BAQARAH, attrs);
 }

 private void playSurah(int surah, AudioAttributes attributes) {
     try {
         MediaPlayer track = new MediaPlayer();
         player = track;
         track.setAudioAttributes(attributes);
         track.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
         String file = String.format(java.util.Locale.ROOT, "%03d.mp3", surah);
         track.setDataSource(RECITATION_BASE + file);
         Runnable prepareTimeout = () -> {
             if (track == player) {
                 state("prepare-timeout-" + surah);
                 stopAudio();
             }
         };
         track.setOnPreparedListener(ready -> {
             if (ready != player) return;
             h.removeCallbacks(prepareTimeout);
             if (PrayerGuard.active(this)) {
                 stopAudio();
                 return;
             }
             cap();
             ready.start();
             state("playing-surah-" + surah + "-volume-"
                 + audio.getStreamVolume(AudioManager.STREAM_MUSIC));
         });
         track.setOnCompletionListener(finished -> {
             if (finished != player) return;
             if (surah == LAST_SURAH || PrayerGuard.active(this)) {
                 idleCompleted = true;
                 state("completed");
                 stopAudio();
                 return;
             }
             player = null;
             finished.release();
             int next = surah == BAQARAH ? FIRST_SHORT_SURAH : surah + 1;
             playSurah(next, attributes);
         });
         track.setOnErrorListener((failed, what, extra) -> {
             if (failed == player) {
                 state("playback-error-" + surah + "-" + what + "-" + extra);
                 stopAudio();
             }
             return true;
         });
         track.prepareAsync();
         h.postDelayed(prepareTimeout, 60000);
     } catch (Exception error) {
         state("error-" + surah + "-" + error.getClass().getSimpleName());
         stopAudio();
     }
 }
 private void stopAudio(){session=false;h.removeCallbacksAndMessages(null);if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}if(ownFocus&&focus!=null)audio.abandonAudioFocusRequest(focus);ownFocus=false;focus=null;if(!PrayerGuard.active(this)&&previous>=0&&applied>=0&&audio.getStreamVolume(AudioManager.STREAM_MUSIC)==applied)audio.setStreamVolume(AudioManager.STREAM_MUSIC,Math.min(previous,20),0);previous=-1;applied=-1;}
 public void onDestroy(){instance=null;idleHandler.removeCallbacksAndMessages(null);volumeHandler.removeCallbacksAndMessages(null);if(prayerNotice!=null)prayerNotice.close();stopAudio();unregisterReceiver(events);unregisterReceiver(prayerGuardChanges);getContentResolver().unregisterContentObserver(volumeObserver);super.onDestroy();}public IBinder onBind(Intent i){return null;}
}
