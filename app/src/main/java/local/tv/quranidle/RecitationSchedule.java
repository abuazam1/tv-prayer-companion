package local.tv.quranidle;

import java.util.Calendar;
import java.util.TimeZone;

/** The television's recitation schedule follows Buraidah's local day. */
final class RecitationSchedule {
    private static final int BAQARAH = 2;
    private static final int DUHA = 93;
    private static final int NAS = 114;

    static int firstSurah(long timeMillis) {
        Calendar day = Calendar.getInstance(TimeZone.getTimeZone("Asia/Riyadh"));
        day.setTimeInMillis(timeMillis);
        int weekday = day.get(Calendar.DAY_OF_WEEK);
        return weekday == Calendar.THURSDAY || weekday == Calendar.FRIDAY ? BAQARAH : DUHA;
    }

    static boolean isLastSurah(int surah) {
        return surah == BAQARAH || surah == NAS;
    }
}
