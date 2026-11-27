package local.tv.quranidle;

import java.time.Instant;

public final class RecitationScheduleTest {
    private static void check(String instant, int expected) {
        int actual = RecitationSchedule.firstSurah(Instant.parse(instant).toEpochMilli());
        if (actual != expected) throw new AssertionError(instant + ": " + actual);
    }

    public static void main(String[] args) {
        // A full week in Riyadh: only Thursday and Friday start with Al-Baqarah.
        for (int day = 23; day <= 29; day++) {
            check("2026-11-" + day + "T09:00:00Z", day == 26 || day == 27 ? 2 : 93);
        }
        // Midnight boundaries must follow Saudi time rather than UTC/device zone.
        check("2026-11-25T20:59:59Z", 93);
        check("2026-11-25T21:00:00Z", 2);
        check("2026-11-27T20:59:59Z", 2);
        check("2026-11-27T21:00:00Z", 93);
        for (int surah = 93; surah <= 114; surah++) {
            if (RecitationSchedule.isLastSurah(surah) != (surah == 114)) {
                throw new AssertionError("Unexpected endpoint: " + surah);
            }
        }
        if (!RecitationSchedule.isLastSurah(2)) throw new AssertionError("Al-Baqarah must play alone");
        System.out.println("Schedule and playlist endpoint checks passed");
    }
}
