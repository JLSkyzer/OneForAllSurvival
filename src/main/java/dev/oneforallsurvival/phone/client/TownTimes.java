package dev.oneforallsurvival.phone.client;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Locale;

/** « 04/12 03:21 », à l'heure du serveur (lot Maire M4). */
final class TownTimes {

    private TownTimes() {}

    static String when(long atMillis, int zoneOffsetSeconds) {
        ZonedDateTime t = Instant.ofEpochMilli(Math.max(0L, atMillis))
                .atZone(ZoneOffset.ofTotalSeconds(zoneOffsetSeconds));
        return String.format(Locale.ROOT, "%02d/%02d %02d:%02d", t.getDayOfMonth(), t.getMonthValue(), t.getHour(),
                t.getMinute());
    }
}
