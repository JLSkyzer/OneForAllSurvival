package dev.oneforallsurvival.townhall;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import dev.oneforallsurvival.economy.EconomyCalendar;

/**
 * Une ligne du registre en texte : français fixe, formaté en {@code Locale.ROOT} (un serveur dédié n'a pas la langue du
 * client). « n° 12 — 05/12/2026 21:40 — Maire Robin — Taxe sur les ventes : 0 % → 5 % (dès demain) — Motif : financer
 * le port ». C'est aussi la ligne de l'archive.
 */
public final class RecordText {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT);
    private static final String SEP = " — ";

    private RecordText() {}

    /** La ligne entière, à l'heure du fuseau réglé de l'économie. */
    public static String line(TownRecord.Entry e) {
        return line(e, EconomyCalendar.configuredZone());
    }

    public static String line(TownRecord.Entry e, ZoneId zone) {
        StringBuilder out = head(e, zone);
        boolean announcement = e.subject().equals(RecordSubject.ANNOUNCEMENT.name());
        if (announcement) {
            if (!e.reason().isEmpty()) {
                out.append(SEP).append("Texte : ").append(e.reason());
            }
        } else if (e.reason().isEmpty()) {
            out.append(SEP).append("(sans motif)");
        } else {
            out.append(SEP).append("Motif : ").append(e.reason());
        }
        return out.toString();
    }

    /**
     * La ligne du tableau de la mairie (clic droit) : comme {@link #line}, sans le texte d'une annonce, dont seul le titre
     * est dit (le texte de la dernière est donné juste au-dessus, les autres se lisent au registre).
     */
    public static String shortLine(TownRecord.Entry e) {
        return shortLine(e, EconomyCalendar.configuredZone());
    }

    public static String shortLine(TownRecord.Entry e, ZoneId zone) {
        return e.subject().equals(RecordSubject.ANNOUNCEMENT.name()) ? head(e, zone).toString() : line(e, zone);
    }

    private static StringBuilder head(TownRecord.Entry e, ZoneId zone) {
        return new StringBuilder("n° ").append(e.seq()).append(SEP)
                .append(TIME.format(Instant.ofEpochMilli(e.epochMillis()).atZone(zone)))
                .append(SEP).append(author(e.author())).append(SEP).append(phrase(e));
    }

    /** L'auteur : « Maire Robin », « Équipe du serveur » (jamais un nom, question 2), « La mairie ». */
    public static String author(RecordAuthor author) {
        return switch (author.kind()) {
            case MAYOR -> author.name().isEmpty() ? "Maire" : "Maire " + author.name();
            case STAFF -> "Équipe du serveur";
            case SYSTEM -> "La mairie";
        };
    }

    /** Ce qui a été décidé, sans auteur ni motif. */
    public static String phrase(TownRecord.Entry e) {
        RecordSubject subject = RecordSubject.byName(e.subject());
        if (subject == null) {
            return e.subject() + (e.target().isEmpty() ? "" : " « " + e.target() + " »")
                    + (e.before().isEmpty() && e.after().isEmpty() ? "" : " : " + e.before() + " → " + e.after());
        }
        String change = e.before() + " → " + e.after();
        return switch (subject) {
            case SALES_TAX -> "Taxe sur les ventes : " + e.before() + " % → " + e.after() + " % (dès demain)";
            case POWER_TAX -> "Taxe sur l'électricité : " + e.before() + " % → " + e.after() + " % (dès demain)";
            case PHONE_TAX -> "Taxe sur le téléphone : " + e.before() + " % → " + e.after() + " % (dès demain)";
            case WEALTH_TAX -> "Impôt sur les coffres-forts : " + e.before() + " % → " + e.after() + " % (dès demain)";
            case FINE_SCALE -> "Barème des amendes, « " + e.target() + " » : " + change + " cuivres (dès demain)";
            case POWER_CAP -> "Plafond du prix de l'électricité : " + change + " cuivres (dès demain)";
            case PHONE_CAP -> "Plafond des tarifs du téléphone : " + change + " cuivres (dès demain)";
            case POWER_PRICE -> "Prix de l'électricité de « " + e.target() + " » : " + change + " cuivres (dès demain)";
            case POWER_SUBSCRIPTION -> "Abonnement de « " + e.target() + " » : " + change + " cuivres (dès demain)";
            case PHONE_TARIFF -> "Tarif de l'opérateur « " + e.target() + " » : " + change + " cuivres (dès demain)";
            case POWER_OWNER -> "Fournisseur d'électricité « " + e.target() + " » : fondateur " + change;
            case PHONE_OWNER -> "Opérateur « " + e.target() + " » : fondateur " + change;
            case POWER_REMOVE -> "Fournisseur d'électricité « " + e.target() + " » supprimé";
            case PHONE_REMOVE -> "Opérateur de téléphone « " + e.target() + " » supprimé";
            case TREASURY_SPEND -> "Dépense du trésor : " + coppers(e.amount())
                    + (e.beneficiaryName().isEmpty() ? "" : " versés à " + e.beneficiaryName());
            case TREASURY_INJECT -> "Injection de l'équipe dans le trésor : " + coppers(e.amount());
            case TREASURY_TAKE -> "Retrait de l'équipe sur le trésor : " + coppers(e.amount());
            case MAYOR_APPOINTED -> "Nomination du maire : " + e.target();
            case MAYOR_REMOVED -> "Fin de mandat du maire : " + e.target();
            case ANNOUNCEMENT -> "Annonce publiée : « " + e.target() + " »";
            case CORRECTION -> "Correction de la ligne n° " + e.corrects();
            case FIELD_ACTION -> "Sur le terrain : " + field(e);
            case WARRANT -> "Mandat de perquisition n° " + e.amount() + " : " + warrantTarget(e);
            case WARRANT_REVOKED -> "Mandat de perquisition n° " + e.amount() + " annulé : " + warrantTarget(e);
            case GRANARY_PRICE -> e.after().equals("0")
                    ? "Le grenier n'achète plus « " + e.target() + " »"
                    : "Le grenier achète « " + e.target() + " » : " + change + " cuivres l'unité, jusqu'à "
                            + e.amount() + " unités";
        };
    }

    private static String warrantTarget(TownRecord.Entry e) {
        return (e.before().equals("zone") ? "zone " : "serrures de ") + e.target();
    }

    /** Un geste de terrain : la cible est le réseau, « avant » la personne touchée, « après » le nom du geste. */
    private static String field(TownRecord.Entry e) {
        String p = e.before();
        String t = "« " + e.target() + " »";
        FieldGesture gesture = FieldGesture.byName(e.after());
        if (gesture == null) {
            return e.after() + " (" + p + ", " + t + ")";
        }
        return switch (gesture) {
            case ACCEPT_CLIENT -> "raccordement de " + p + " accepté chez " + t;
            case REFUSE_CLIENT -> "demande de " + p + " refusée chez " + t;
            case CUT -> "courant de " + p + " coupé (fournisseur " + t + ")";
            case RESTORE -> "courant de " + p + " rétabli (fournisseur " + t + ")";
            case DETACH -> "compteur de " + p + " détaché de " + t;
            case PAIR_METER -> "compteur de " + p + " jumelé à " + t;
            case PAIR_BREAKER -> "disjoncteur de " + p + " jumelé à " + t;
            case BREAKER_OPEN -> "disjoncteur de " + p + " ouvert (fournisseur " + t + ")";
            case BREAKER_CLOSE -> "disjoncteur de " + p + " refermé (fournisseur " + t + ")";
            case BREAK_STATION -> "poste de " + t + " démonté";
            case BREAK_METER -> "compteur de " + p + " démonté (fournisseur " + t + ")";
            case BREAK_BREAKER -> "disjoncteur de " + p + " démonté (fournisseur " + t + ")";
            case BREAK_ANTENNA -> "antenne de " + t + " démontée";
            case PLACE_STATION -> "poste de " + t + " reposé";
            case PLACE_ANTENNA -> "antenne de " + t + " reposée";
            case FOUND_SUPPLIER -> "fournisseur " + t + " fondé au nom de " + p;
            case FOUND_OPERATOR -> "opérateur " + t + " fondé au nom de " + p;
        };
    }

    private static String coppers(long amount) {
        return amount + (amount > 1L ? " cuivres" : " cuivre");
    }
}
