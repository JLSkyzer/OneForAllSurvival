package dev.oneforallsurvival.police.alert;

import javax.annotation.Nullable;

/**
 * Les règles pures de l'alerte avec repère (lot P5) : le délai entre deux appels, la durée de vie d'une alerte, l'arrivée
 * d'un policier sur place, le texte d'une étiquette. Aucun monde ici : {@link RoleAlerts} s'en sert sur le fil du serveur.
 */
public final class AlertRules {

    /** Un nom de transmetteur ou d'appelant qui s'écrit : au plus cette longueur (le paquet la reprend). */
    public static final int MAX_LABEL = 32;

    private AlertRules() {}

    /** Peut-on appeler ? {@code lastCall} négatif : jamais appelé. Le délai se compte en ticks du monde. */
    public static boolean mayCall(long lastCall, long now, long cooldownTicks) {
        return lastCall < 0 || now < lastCall || now - lastCall >= cooldownTicks;
    }

    /** Secondes qu'il faut encore attendre avant le prochain appel (0 quand il est permis). */
    public static int secondsToWait(long lastCall, long now, long cooldownTicks) {
        if (mayCall(lastCall, now, cooldownTicks)) {
            return 0;
        }
        return (int) ((cooldownTicks - (now - lastCall) + 19) / 20);
    }

    /** Une alerte née à {@code created} est-elle expirée à {@code now} (durée de vie {@code lifeTicks}) ? */
    public static boolean expired(long created, long now, long lifeTicks) {
        return now - created >= lifeTicks;
    }

    /** Secondes qu'il reste à vivre à une alerte (au moins 0). */
    public static int secondsLeft(long created, long now, long lifeTicks) {
        return (int) Math.max(0, (lifeTicks - (now - created) + 19) / 20);
    }

    /** Un policier à {@code distanceSquared} de l'alerte est-il arrivé (rayon en blocs) ? */
    public static boolean arrived(double distanceSquared, double radius) {
        return distanceSquared <= radius * radius;
    }

    /**
     * Une étiquette écrite par un joueur : espaces de bord retirés, suites d'espaces et caractères de contrôle ramenés à
     * une seule espace, coupée à {@code max} sans couper un caractère en deux. {@code null} se lit vide.
     */
    public static String cleanLabel(@Nullable String raw, int max) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        boolean space = true;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isISOControl(c) || Character.isWhitespace(c)) {
                if (!space) {
                    out.append(' ');
                    space = true;
                }
            } else {
                out.append(c);
                space = false;
            }
        }
        String text = out.toString().trim();
        if (text.length() <= max) {
            return text;
        }
        int end = max;
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end).trim();
    }
}
