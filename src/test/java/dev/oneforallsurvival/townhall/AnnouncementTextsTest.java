package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Les textes que la mairie compose : chaque sujet automatique, en clair, avec et sans motif ; la copie d'Écho. */
class AnnouncementTextsTest {

    private static TownRecord.Entry ligne(RecordSubject subject, String target, String after, String reason) {
        return new TownRecord.Entry(1L, 0L, RecordAuthor.system(), subject.name(), target, "0", after, 0L, null, "",
                reason, -1L);
    }

    private static void attend(TownRecord.Entry entry, String titre, String texte) {
        assertArrayEquals(new String[] {titre, texte}, AnnouncementTexts.forDecision(entry).orElseThrow());
    }

    @Test
    void lesTaxes() {
        attend(ligne(RecordSubject.SALES_TAX, "", "5", ""), "Taxe sur les ventes",
                "La taxe sur les ventes sera de 5 % à partir de demain (minuit).");
        attend(ligne(RecordSubject.POWER_TAX, "", "7", "financer le port"), "Taxe sur l'électricité",
                "La taxe sur l'électricité sera de 7 % à partir de demain (minuit). Motif : financer le port");
        attend(ligne(RecordSubject.PHONE_TAX, "", "0", ""), "Taxe sur le téléphone",
                "La taxe sur le téléphone sera de 0 % à partir de demain (minuit).");
        attend(ligne(RecordSubject.WEALTH_TAX, "", "2", ""), "Impôt sur les coffres-forts",
                "L'impôt sur les coffres-forts et les pièces portées sera de 2 % à partir de demain (minuit).");
    }

    @Test
    void lesSuppressionsEtLeMaire() {
        attend(ligne(RecordSubject.POWER_REMOVE, "Courant", "", "abandon"), "Fournisseur d'électricité supprimé",
                "Le fournisseur d'électricité « Courant » est supprimé. Motif : abandon");
        attend(ligne(RecordSubject.PHONE_REMOVE, "Ondes", "", ""), "Opérateur de téléphone supprimé",
                "L'opérateur de téléphone « Ondes » est supprimé.");
        attend(ligne(RecordSubject.MAYOR_APPOINTED, "Robin", "Robin", "élu"), "Un nouveau maire",
                "Robin est désormais le maire de l'île. Motif : élu");
        attend(ligne(RecordSubject.MAYOR_REMOVED, "Robin", "", ""), "Fin de mandat du maire",
                "Robin n'est plus le maire de l'île.");
    }

    @Test
    void lesAutresSujetsNeSAnnoncentPas() {
        Set<RecordSubject> annonces = Set.of(RecordSubject.SALES_TAX, RecordSubject.POWER_TAX, RecordSubject.PHONE_TAX,
                RecordSubject.POWER_REMOVE, RecordSubject.PHONE_REMOVE, RecordSubject.MAYOR_APPOINTED,
                RecordSubject.MAYOR_REMOVED, RecordSubject.WEALTH_TAX, RecordSubject.FINE_SCALE);
        for (RecordSubject subject : RecordSubject.values()) {
            assertEquals(annonces.contains(subject),
                    AnnouncementTexts.forDecision(ligne(subject, "x", "1", "")).isPresent(), subject.name());
        }
        TownRecord.Entry future = new TownRecord.Entry(1L, 0L, RecordAuthor.system(), "FUTUR", "", "", "", 0L, null,
                "", "", -1L);
        assertTrue(AnnouncementTexts.forDecision(future).isEmpty(), "sujet inconnu");
    }

    @Test
    void laCopieDEchoEstCoupeeALaBorne() {
        Announcements.Announcement a = new Announcements.Announcement(1L, 0L, RecordAuthor.system(), true, "Titre",
                "x".repeat(40));
        assertEquals("Titre — " + "x".repeat(40), AnnouncementTexts.echo(a, 280));
        String coupee = AnnouncementTexts.echo(a, 20);
        assertEquals(20, coupee.length());
        assertEquals("Titre — " + "x".repeat(11) + "…", coupee);
    }

    @Test
    void laLigneDUneAnnonceDitQuandEtQui() {
        ZoneId paris = ZoneId.of("Europe/Paris");
        long t = ZonedDateTime.of(2026, 12, 5, 21, 40, 0, 0, paris).toInstant().toEpochMilli();
        Announcements.Announcement a = new Announcements.Announcement(1L, t,
                new RecordAuthor(null, "Robin", RecordAuthor.Kind.MAYOR), false, "Fête", "Samedi.");
        assertEquals("05/12/2026 21:40 — Maire Robin — Fête : Samedi.", AnnouncementTexts.line(a, paris));
    }
}
