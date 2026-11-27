package local.tv.quranidle;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.Locale;

public class IdleService extends Service {
    private static final String TAG = "QuranIdle";
    private static final String RECITATION_BASE =
        "https://cdn.mp3quran.net/audio/maher-muaiqly/r1/";
    private static final int STREAM = AudioManager.STREAM_MUSIC;
    private static final int RECITATION_LIMIT = 7;
    private static final int VOLUME_LIMIT = 20;
    private static final long IDLE_DELAY = 15 * 60_000L;
    private static final long POLL_INTERVAL = 5_000L;
    private static final long RETRY_DELAY = 60_000L;
    private static final AudioAttributes RECITATION_AUDIO = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build();

    private static IdleService instance;
    private final Handler idleHandler = new Handler(Looper.getMainLooper());
    private final Handler playbackHandler = new Handler(Looper.getMainLooper());
    private final Handler volumeHandler = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private PowerManager power;
    private PrayerNotice prayerNotice;
    private Notification notification;
    private MediaPlayer player;
    private AudioFocusRequest focus;
    private long lastInteraction;
    private long lastIdleTick;
    private long retryAt;
    private long playbackGeneration;
    private boolean dreaming;
    private boolean idleCompleted;
    private boolean session;
    private int firstSurah;
    private int pendingSurah;
    private int sessionFirstSurah;
    private int previousVolume = -1;
    private int appliedVolume = -1;

    static void userActivity() {
        IdleService service = instance;
        if (service != null) service.resetIdle();
    }

    private void resetIdle() {
        lastInteraction = SystemClock.elapsedRealtime();
        retryAt = 0;
        idleCompleted = false;
        firstSurah = 0;
        pendingSurah = 0;
        stopAudio();
    }

    private final Runnable idleWatch = new Runnable() {
        @Override public void run() {
            lastIdleTick = SystemClock.elapsedRealtime();
            if (session && sessionFirstSurah
                    != RecitationSchedule.firstSurah(System.currentTimeMillis())) {
                state("schedule-day-changed");
                stopAudio();
            }
            maybeStartRecitation();
            idleHandler.postDelayed(this, POLL_INTERVAL);
        }
    };

    private boolean canPlay() {
        return power.isInteractive() && !PrayerGuard.active(this)
            && !prayerNotice.isAdhanActive() && !audio.isMusicActive()
            && !audio.isStreamMute(STREAM) && audio.getStreamVolume(STREAM) > 0;
    }

    private void maybeStartRecitation() {
        long now = SystemClock.elapsedRealtime();
        if (session || idleCompleted || now - lastInteraction < IDLE_DELAY || now < retryAt
                || !canPlay()) return;

        int scheduledFirst = RecitationSchedule.firstSurah(System.currentTimeMillis());
        if (scheduledFirst != firstSurah) {
            firstSurah = scheduledFirst;
            pendingSurah = scheduledFirst;
        }
        state("idle-timer-start");
        startRecitation(pendingSurah, false);
    }

    private final BroadcastReceiver screenEvents = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_DREAMING_STARTED.equals(action)) {
                dreaming = true;
                Log.i(TAG, "dream-start");
                maybeStartRecitation();
            } else if (Intent.ACTION_DREAMING_STOPPED.equals(action)) {
                dreaming = false;
                // The prayer broadcast can itself close the screensaver.
                if (!PrayerGuard.active(IdleService.this)) resetIdle();
                Log.i(TAG, "dream-end");
            } else {
                dreaming = false;
                resetIdle();
            }
        }
    };

    void yieldRecitationForPrayer() {
        if (!session) return;
        state("paused-for-prayer");
        stopAudio();
    }

    private final Runnable volumeLimit = new Runnable() {
        @Override public void run() {
            capVolume();
            PrayerGuard.enforce(IdleService.this);
            volumeHandler.postDelayed(this, 250);
        }
    };

    private final ContentObserver volumeObserver = new ContentObserver(volumeHandler) {
        @Override public void onChange(boolean self) {
            capVolume();
            PrayerGuard.enforce(IdleService.this);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
        power = getSystemService(PowerManager.class);
        lastInteraction = SystemClock.elapsedRealtime();
        createNotification();
        startForeground(1, notification);
        AccessRecovery.restore(this);
        prayerNotice = new PrayerNotice(this);
        instance = this;

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_DREAMING_STARTED);
        filter.addAction(Intent.ACTION_DREAMING_STOPPED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenEvents, filter, Context.RECEIVER_EXPORTED);
        getContentResolver().registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver);
        volumeHandler.post(volumeLimit);
        idleHandler.post(idleWatch);
        state("armed");
        prayerNotice.refresh();
    }

    private void createNotification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
            "idle", "التلاوة عند الخمول", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
            PendingIntent.FLAG_IMMUTABLE);
        notification = new Notification.Builder(this, "idle")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("التلاوة عند الخمول مفعّلة")
            .setContentText("البقرة وقصار المفصل — ماهر المعيقلي")
            .setOngoing(true)
            .setContentIntent(open)
            .build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        startForeground(1, notification);
        prayerNotice.check();
        String action = intent == null ? null : intent.getAction();
        if ("test".equals(action)) {
            if (!session && canPlay()) {
                startRecitation(RecitationSchedule.firstSurah(System.currentTimeMillis()), true);
            }
        } else if ("adhan-test".equals(action)) {
            prayerNotice.testAdhan();
        } else if ("prayer-test".equals(action)) {
            prayerNotice.preview();
        }
        return START_STICKY;
    }

    private void capVolume() {
        int limit = session ? RECITATION_LIMIT : VOLUME_LIMIT;
        int maximum = Math.min(limit, audio.getStreamMaxVolume(STREAM));
        if (audio.getStreamVolume(STREAM) > maximum) {
            audio.setStreamVolume(STREAM, maximum, 0);
            if (session) appliedVolume = maximum;
        }
    }

    private void startRecitation(int surah, boolean preview) {
        session = true;
        sessionFirstSurah = preview ? surah : firstSurah;
        long generation = ++playbackGeneration;
        AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(RECITATION_AUDIO)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(change -> {
                if (generation == playbackGeneration && change < 0) {
                    deferPlayback("audio-focus-lost", POLL_INTERVAL, preview);
                }
            }, playbackHandler)
            .build();
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            deferPlayback("no-audio-focus", RETRY_DELAY, preview);
            return;
        }
        focus = request;
        previousVolume = audio.getStreamVolume(STREAM);
        capVolume();
        if (preview) playbackHandler.postDelayed(this::stopAudio, 20_000);
        prepareSurah(surah, preview);
    }

    private void prepareSurah(int surah, boolean preview) {
        try {
            MediaPlayer track = new MediaPlayer();
            player = track;
            track.setAudioAttributes(RECITATION_AUDIO);
            track.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            String file = String.format(Locale.ROOT, "%03d.mp3", surah);
            track.setDataSource(RECITATION_BASE + file);
            Runnable timeout = () -> {
                if (track == player) deferPlayback("prepare-timeout-" + surah, RETRY_DELAY, preview);
            };
            track.setOnPreparedListener(ready -> {
                if (ready != player) return;
                playbackHandler.removeCallbacks(timeout);
                if (!canPlay()) {
                    deferPlayback("playback-deferred", POLL_INTERVAL, preview);
                    return;
                }
                try {
                    capVolume();
                    ready.start();
                    state("playing-surah-" + surah + "-volume-" + audio.getStreamVolume(STREAM));
                } catch (IllegalStateException error) {
                    deferPlayback("start-failed-" + surah, RETRY_DELAY, preview);
                }
            });
            track.setOnCompletionListener(finished -> {
                if (finished != player) return;
                if (RecitationSchedule.isLastSurah(surah) || preview) {
                    if (!preview) idleCompleted = true;
                    state("completed");
                    stopAudio();
                    return;
                }
                pendingSurah = surah + 1;
                player = null;
                finished.release();
                prepareSurah(pendingSurah, false);
            });
            track.setOnErrorListener((failed, what, extra) -> {
                if (failed == player) {
                    deferPlayback("playback-error-" + surah + "-" + what + "-" + extra,
                        RETRY_DELAY, preview);
                }
                return true;
            });
            track.prepareAsync();
            playbackHandler.postDelayed(timeout, RETRY_DELAY);
        } catch (Exception error) {
            deferPlayback("prepare-failed-" + surah + "-" + error.getClass().getSimpleName(),
                RETRY_DELAY, preview);
        }
    }

    private void deferPlayback(String reason, long delay, boolean preview) {
        if (!preview) retryAt = SystemClock.elapsedRealtime() + delay;
        state(reason);
        stopAudio();
    }

    private void stopAudio() {
        if (!session) return;
        session = false;
        playbackGeneration++;
        playbackHandler.removeCallbacksAndMessages(null);
        if (player != null) {
            MediaPlayer stopped = player;
            player = null;
            stopped.release();
        }
        if (focus != null) {
            audio.abandonAudioFocusRequest(focus);
            focus = null;
        }
        if (!PrayerGuard.active(this) && appliedVolume >= 0 && previousVolume >= 0
                && !audio.isStreamMute(STREAM) && audio.getStreamVolume(STREAM) == appliedVolume) {
            audio.setStreamVolume(STREAM, Math.min(previousVolume, VOLUME_LIMIT), 0);
        }
        previousVolume = -1;
        appliedVolume = -1;
    }

    private void state(String value) {
        Log.i(TAG, value);
        getSharedPreferences("state", MODE_PRIVATE).edit().putString("last", value)
            .putLong("at", System.currentTimeMillis()).apply();
    }

    @Override protected void dump(FileDescriptor fd, PrintWriter out, String[] args) {
        long now = SystemClock.elapsedRealtime();
        out.println("idleAgeMs=" + (now - lastInteraction) + " idleDelayMs=" + IDLE_DELAY);
        out.println("session=" + session + " idleCompleted=" + idleCompleted + " dreaming=" + dreaming);
        out.println("interactive=" + power.isInteractive() + " musicActive=" + audio.isMusicActive()
            + " prayerActive=" + PrayerGuard.active(this) + " adhanActive=" + prayerNotice.isAdhanActive());
        out.println("pendingSurah=" + pendingSurah + " retryInMs=" + Math.max(0, retryAt - now));
        out.println("nextStartSurah=" + RecitationSchedule.firstSurah(System.currentTimeMillis()));
        out.println("idleWatchTickAgeMs=" + (now - lastIdleTick));
        out.println("lastState=" + getSharedPreferences("state", MODE_PRIVATE).getString("last", "none"));
    }

    @Override public void onDestroy() {
        instance = null;
        idleHandler.removeCallbacksAndMessages(null);
        volumeHandler.removeCallbacksAndMessages(null);
        stopAudio();
        prayerNotice.close();
        unregisterReceiver(screenEvents);
        getContentResolver().unregisterContentObserver(volumeObserver);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
