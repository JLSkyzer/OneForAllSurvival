package dev.oneforallsurvival.phone.echo;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les règles pures d'Écho (lot T5, tâche 2), sans monde ni serveur : mentions trouvées dans un texte, instants, jour du
 * quota officiel, suspension.
 */
public final class EchoRules {

    /** « Toujours » : la suspension n'a pas de fin. */
    public static final long FOREVER = Long.MAX_VALUE;
    /** Une suspension à durée dépasse un an au plus (jamais lue plus longue qu'elle n'a pu être posée). */
    public static final long MAX_SUSPENSION_MILLIS = 366L * 24 * 3_600_000L;
    public static final long MINUTE = 60_000L;
    public static final long DAY = 24L * 3_600_000L;

    /**
     * Un nom de joueur Minecraft après « @ » : 3 à 16 caractères {@code [A-Za-z0-9_]}, ni précédé ni suivi d'un autre
     * caractère de nom (« a@bcd » d'une adresse et un nom trop long ne mentionnent personne). La ponctuation et les
     * espaces finissent un nom.
     */
    private static final Pattern MENTION = Pattern.compile("(?<![A-Za-z0-9_])@([A-Za-z0-9_]{3,16})(?![A-Za-z0-9_])");

    private EchoRules() {}

    /**
     * Les noms mentionnés dans ce texte, dans l'ordre où ils apparaissent, sans doublon (la casse ne compte pas : la
     * première écriture est gardée), {@code max} au plus. Ce ne sont que des noms écrits : savoir s'ils désignent un
     * joueur connu est l'affaire du serveur.
     */
    public static List<String> mentionNames(String text, int max) {
        if (text == null || max <= 0 || text.indexOf('@') < 0) {
            return List.of();
        }
        Map<String, String> seen = new LinkedHashMap<>();
        Matcher m = MENTION.matcher(text);
        while (m.find() && seen.size() < max) {
            seen.putIfAbsent(m.group(1).toLowerCase(Locale.ROOT), m.group(1));
        }
        return new ArrayList<>(seen.values());
    }

    /** L'instant arrondi à la minute (ce qu'un lecteur voit : pas d'horodatage plus fin). */
    public static long minute(long at) {
        long a = Math.max(0L, at);
        return a - a % MINUTE;
    }

    /** Un instant lu du disque ou d'une horloge qui a reculé : jamais négatif, jamais dans le futur. */
    public static long clampAt(long at, long now) {
        return Math.max(0L, Math.min(at, Math.max(0L, now)));
    }

    /** Une publication de plus de {@code keepDays} jours ({@code keepDays} <= 0 : tout est périmé). */
    public static boolean expired(long at, long now, int keepDays) {
        return now - at > Math.max(0, keepDays) * DAY;
    }

    /** Le jour de ce calendrier (numéro de jour depuis 1970) où tombe cet instant : la clé du quota officiel. */
    public static long dayOf(long now, ZoneId zone) {
        return Instant.ofEpochMilli(Math.max(0L, now)).atZone(zone).toLocalDate().toEpochDay();
    }

    /**
     * La fin d'une suspension de {@code hours} heures posée à {@code now}, ramenée à la plus longue durée permise. Une
     * suspension « toujours » s'écrit {@link #FOREVER}, jamais par ce calcul.
     */
    public static long suspensionUntil(long now, long hours) {
        long span = Math.max(0L, Math.min(hours, MAX_SUSPENSION_MILLIS / 3_600_000L)) * 3_600_000L;
        return Math.max(0L, now) + span;
    }

    /**
     * Ce compte est-il suspendu à {@code now} ? « Toujours », ou jusqu'à un instant pas encore passé. Une fin plus
     * lointaine que la plus longue suspension qu'on puisse poser (horloge reculée, disque corrompu) est ramenée à
     * {@code now} + cette durée : elle ne bloque jamais plus longtemps.
     */
    public static boolean suspended(long until, long now) {
        if (until == FOREVER) {
            return true;
        }
        long capped = Math.min(until, Math.max(0L, now) + MAX_SUSPENSION_MILLIS);
        return now < capped;
    }
}
