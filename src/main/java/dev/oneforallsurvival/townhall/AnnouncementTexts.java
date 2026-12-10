package dev.oneforallsurvival.townhall;

import dev.oneforallsurvival.phone.PhoneConfig;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/**
 * Les textes des annonces (lot M1, tâche 4) : ceux que la mairie compose d'elle-même d'après une ligne du registre, la
 * copie sur Écho, la ligne de {@code /townhall announcements}. Français fixe, comme {@link RecordText} : ces textes sont
 * enregistrés et un serveur dédié n'a pas la langue du client.
 */
public final class AnnouncementTexts {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT);
    private static final String SEP = " — ";

    private AnnouncementTexts() {}

    /**
     * {@code {titre, texte}} de l'annonce automatique de cette décision : les taxes, le barème des amendes, la
     * suppression d'un fournisseur ou
     * d'un opérateur, la nomination et le retrait du maire. Vide pour tout autre sujet (et pour un sujet inconnu).
     */
    public static Optional<String[]> forDecision(TownRecord.Entry entry) {
        RecordSubject subject = RecordSubject.byName(entry.subject());
        if (subject == null) {
            return Optional.empty();
        }
        return switch (subject) {
            case SALES_TAX -> tax(entry, "Taxe sur les ventes", "La taxe sur les ventes");
            case POWER_TAX -> tax(entry, "Taxe sur l'électricité", "La taxe sur l'électricité");
            case PHONE_TAX -> tax(entry, "Taxe sur le téléphone", "La taxe sur le téléphone");
            case WEALTH_TAX -> tax(entry, "Impôt sur les coffres-forts", "L'impôt sur les coffres-forts et les pièces portées");
            case FINE_SCALE -> of(entry, "Barème des amendes", "L'amende « " + entry.target() + " » sera de "
                    + entry.after() + " cuivres à partir de demain (minuit).");
            case POWER_REMOVE -> of(entry, "Fournisseur d'électricité supprimé",
                    "Le fournisseur d'électricité « " + entry.target() + " » est supprimé.");
            case PHONE_REMOVE -> of(entry, "Opérateur de téléphone supprimé",
                    "L'opérateur de téléphone « " + entry.target() + " » est supprimé.");
            case MAYOR_APPOINTED -> of(entry, "Un nouveau maire",
                    entry.target() + " est désormais le maire de l'île.");
            case MAYOR_REMOVED -> of(entry, "Fin de mandat du maire",
                    entry.target() + " n'est plus le maire de l'île.");
            default -> Optional.empty();
        };
    }

    private static Optional<String[]> tax(TownRecord.Entry entry, String title, String subject) {
        return of(entry, title, subject + " sera de " + entry.after() + " % à partir de demain (minuit).");
    }

    private static Optional<String[]> of(TownRecord.Entry entry, String title, String text) {
        return Optional.of(new String[] {title,
                entry.reason().isEmpty() ? text : text + " Motif : " + entry.reason()});
    }

    /** La publication d'Écho : « Titre — texte », coupée à {@code echoMaxText}. */
    public static String echo(Announcements.Announcement announcement) {
        return echo(announcement, PhoneConfig.echoMaxText());
    }

    static String echo(Announcements.Announcement announcement, int max) {
        return AnnouncementRules.shorten(announcement.title() + SEP + announcement.text(), max);
    }

    /** « 05/12/2026 21:40 — Maire Robin — Titre : texte ». */
    public static String line(Announcements.Announcement a, ZoneId zone) {
        return TIME.format(Instant.ofEpochMilli(a.epochMillis()).atZone(zone)) + SEP + RecordText.author(a.author())
                + SEP + a.title() + " : " + a.text();
    }
}
