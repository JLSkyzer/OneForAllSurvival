package dev.oneforallsurvival.mine;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Les heures de reset, règle pure. Les resets tombent à {@code hour}:00 heure du serveur ; avec un intervalle multiple
 * de 24 h ils tombent un jour sur n (jours alignés sur le jour 0 du calendrier), sinon toutes les n heures à partir de
 * l'heure fixe la plus récente.
 */
public final class MineSchedule {

    /** Les avertissements, en secondes avant le reset. */
    public static final int[] WARNING_SECONDS = {10, 60, 600};

    private MineSchedule() {}

    /** Le dernier reset prévu à l'instant {@code now} ou avant. */
    public static Instant lastBoundary(Instant now, ZoneId zone, int hour, int intervalHours) {
        ZonedDateTime n = now.atZone(zone);
        LocalDate day = n.toLocalDate();
        ZonedDateTime anchor = day.atTime(hour, 0).atZone(zone);
        if (anchor.isAfter(n)) {
            day = day.minusDays(1);
            anchor = day.atTime(hour, 0).atZone(zone);
        }
        if (intervalHours % 24 == 0) {
            long days = Math.max(1, intervalHours / 24);
            long back = Math.floorMod(day.toEpochDay(), days);
            return day.minusDays(back).atTime(hour, 0).atZone(zone).toInstant();
        }
        long step = intervalHours * 3600L;
        long diff = now.getEpochSecond() - anchor.toEpochSecond();
        return Instant.ofEpochSecond(anchor.toEpochSecond() + (diff / step) * step);
    }

    /** Le premier reset prévu strictement après {@code now}. */
    public static Instant nextBoundary(Instant now, ZoneId zone, int hour, int intervalHours) {
        Instant last = lastBoundary(now, zone, hour, intervalHours);
        if (intervalHours % 24 == 0) {
            return last.atZone(zone).plusDays(Math.max(1, intervalHours / 24)).toInstant();
        }
        return last.plusSeconds(intervalHours * 3600L);
    }

    /** La mine est périmée : son dernier reset date d'avant le dernier reset prévu. */
    public static boolean isStale(long lastResetMillis, Instant now, ZoneId zone, int hour, int intervalHours) {
        return Instant.ofEpochMilli(lastResetMillis).isBefore(lastBoundary(now, zone, hour, intervalHours));
    }

    /**
     * Le prochain avertissement à donner : le plus petit seuil (10, 60, 600 s) atteint et pas encore envoyé d'après
     * {@code sentMask} ; 0 s'il n'y en a pas.
     */
    public static int dueWarning(long remainingSeconds, int sentMask) {
        for (int i = 0; i < WARNING_SECONDS.length; i++) {
            if (remainingSeconds <= WARNING_SECONDS[i] && (sentMask & (1 << i)) == 0) {
                return WARNING_SECONDS[i];
            }
        }
        return 0;
    }

    /** Le masque après l'envoi du seuil donné : ce seuil et tous les plus grands sont réputés envoyés. */
    public static int markSent(int sentMask, int threshold) {
        int mask = sentMask;
        for (int i = 0; i < WARNING_SECONDS.length; i++) {
            if (WARNING_SECONDS[i] >= threshold) {
                mask |= 1 << i;
            }
        }
        return mask;
    }
}
