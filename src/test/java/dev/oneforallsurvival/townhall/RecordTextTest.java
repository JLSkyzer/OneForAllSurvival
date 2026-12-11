package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Une ligne du registre en texte français fixe : une phrase par sujet, auteur et motif. */
class RecordTextTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final long T = ZonedDateTime.of(2026, 12, 5, 21, 40, 0, 0, PARIS).toInstant().toEpochMilli();
    private static final RecordAuthor ROBIN = new RecordAuthor(ID, "Robin", RecordAuthor.Kind.MAYOR);
    private static final RecordAuthor EQUIPE = new RecordAuthor(null, "", RecordAuthor.Kind.STAFF);

    private static TownRecord.Entry ligne(long seq, RecordAuthor auteur, String sujet, String cible, String avant,
            String apres, long montant, String beneficiaire, String motif, long corrige) {
        return new TownRecord.Entry(seq, T, auteur, sujet, cible, avant, apres, montant,
                beneficiaire.isEmpty() ? null : ID, beneficiaire, motif, corrige);
    }

    private static String texte(RecordSubject sujet, String cible, String avant, String apres, long montant,
            String beneficiaire, String motif) {
        return RecordText.line(ligne(12, ROBIN, sujet.name(), cible, avant, apres, montant, beneficiaire, motif, -1),
                PARIS);
    }

    @Test
    void laPhraseDeReference() {
        assertEquals("n° 12 — 05/12/2026 21:40 — Maire Robin — Taxe sur les ventes : 0 % → 5 % (dès demain)"
                + " — Motif : financer le port",
                texte(RecordSubject.SALES_TAX, "", "0", "5", 0, "", "financer le port"));
    }

    @Test
    void chaqueSujetAEnPhraseEnClair() {
        assertEquals("Taxe sur l'électricité : 2 % → 7 % (dès demain)",
                phrase(RecordSubject.POWER_TAX, "", "2", "7", 0, ""));
        assertEquals("Taxe sur le téléphone : 0 % → 3 % (dès demain)",
                phrase(RecordSubject.PHONE_TAX, "", "0", "3", 0, ""));
        assertEquals("Plafond du prix de l'électricité : 100 → 80 cuivres (dès demain)",
                phrase(RecordSubject.POWER_CAP, "", "100", "80", 0, ""));
        assertEquals("Plafond des tarifs du téléphone : 50 → 60 cuivres (dès demain)",
                phrase(RecordSubject.PHONE_CAP, "", "50", "60", 0, ""));
        assertEquals("Prix de l'électricité de « Soleil » : 10 → 12 cuivres (dès demain)",
                phrase(RecordSubject.POWER_PRICE, "Soleil", "10", "12", 0, ""));
        assertEquals("Abonnement de « Soleil » : 0 → 30 cuivres (dès demain)",
                phrase(RecordSubject.POWER_SUBSCRIPTION, "Soleil", "0", "30", 0, ""));
        assertEquals("Tarif de l'opérateur « Aube » : 1 → 2 cuivres (dès demain)",
                phrase(RecordSubject.PHONE_TARIFF, "Aube", "1", "2", 0, ""));
        assertEquals("Fournisseur d'électricité « Soleil » : fondateur Maelle → Robin",
                phrase(RecordSubject.POWER_OWNER, "Soleil", "Maelle", "Robin", 0, ""));
        assertEquals("Opérateur « Aube » : fondateur Maelle → Robin",
                phrase(RecordSubject.PHONE_OWNER, "Aube", "Maelle", "Robin", 0, ""));
        assertEquals("Fournisseur d'électricité « Soleil » supprimé",
                phrase(RecordSubject.POWER_REMOVE, "Soleil", "", "", 0, ""));
        assertEquals("Opérateur de téléphone « Aube » supprimé",
                phrase(RecordSubject.PHONE_REMOVE, "Aube", "", "", 0, ""));
        assertEquals("Barème des amendes, « Vol » : 500 → 800 cuivres (dès demain)",
                phrase(RecordSubject.FINE_SCALE, "Vol", "500", "800", 0, ""));
        assertEquals("Dépense du trésor : 60 cuivres versés à Maelle",
                phrase(RecordSubject.TREASURY_SPEND, "", "", "", 60, "Maelle"));
        assertEquals("Dépense du trésor : 1 cuivre",
                phrase(RecordSubject.TREASURY_SPEND, "", "", "", 1, ""));
        assertEquals("Injection de l'équipe dans le trésor : 500 cuivres",
                phrase(RecordSubject.TREASURY_INJECT, "", "", "", 500, ""));
        assertEquals("Retrait de l'équipe sur le trésor : 200 cuivres",
                phrase(RecordSubject.TREASURY_TAKE, "", "", "", 200, ""));
        assertEquals("Nomination du maire : Robin", phrase(RecordSubject.MAYOR_APPOINTED, "Robin", "", "", 0, ""));
        assertEquals("Fin de mandat du maire : Robin", phrase(RecordSubject.MAYOR_REMOVED, "Robin", "", "", 0, ""));
        assertEquals("Annonce publiée : « Fête du port »",
                phrase(RecordSubject.ANNOUNCEMENT, "Fête du port", "", "", 0, ""));
    }

    @Test
    void touteLaListeDesSujetsEstCouverte() {
        for (RecordSubject s : RecordSubject.values()) {
            if (s == RecordSubject.CORRECTION) {
                continue;
            }
            String p = phrase(s, "X", "1", "2", 3, "Y");
            assertTrue(!p.isBlank() && !p.contains(s.name()), s + " n'a pas de phrase : " + p);
        }
    }

    private static String phrase(RecordSubject s, String cible, String avant, String apres, long montant,
            String beneficiaire) {
        return RecordText.phrase(ligne(1, ROBIN, s.name(), cible, avant, apres, montant, beneficiaire, "", -1));
    }

    @Test
    void uneCorrectionCiteSaLigne() {
        TownRecord.Entry e = ligne(14, EQUIPE, RecordSubject.CORRECTION.name(), "", "", "", 0, "", "erreur de frappe",
                12);
        assertEquals("n° 14 — 05/12/2026 21:40 — Équipe du serveur — Correction de la ligne n° 12"
                + " — Motif : erreur de frappe", RecordText.line(e, PARIS));
    }

    @Test
    void lEquipeSansNomSEcritEquipeDuServeur() {
        TownRecord.Entry e = ligne(1, EQUIPE, RecordSubject.POWER_REMOVE.name(), "Soleil", "", "", 0, "", "x", -1);
        assertTrue(RecordText.line(e, PARIS).contains(" — Équipe du serveur — "));
        TownRecord.Entry nommee = ligne(1, new RecordAuthor(ID, "Maelle", RecordAuthor.Kind.STAFF),
                RecordSubject.POWER_REMOVE.name(), "Soleil", "", "", 0, "", "x", -1);
        assertTrue(RecordText.line(nommee, PARIS).contains(" — Équipe du serveur — "),
                "question 2 : jamais le nom de l'équipe");
        assertTrue(!RecordText.line(nommee, PARIS).contains("Maelle"));
    }

    @Test
    void sansMotifLaLigneLeDit() {
        String t = texte(RecordSubject.POWER_TAX, "", "0", "3", 0, "", "");
        assertTrue(t.endsWith("(dès demain) — (sans motif)"), t);
    }

    @Test
    void chaqueGesteDeTerrainAEnPhraseEnClair() {
        assertEquals(17, FieldGesture.values().length, "un geste neuf a sa phrase ici");
        assertTerrain(FieldGesture.ACCEPT_CLIENT, "raccordement de Maelle accepté chez « Soleil »");
        assertTerrain(FieldGesture.REFUSE_CLIENT, "demande de Maelle refusée chez « Soleil »");
        assertTerrain(FieldGesture.CUT, "courant de Maelle coupé (fournisseur « Soleil »)");
        assertTerrain(FieldGesture.RESTORE, "courant de Maelle rétabli (fournisseur « Soleil »)");
        assertTerrain(FieldGesture.DETACH, "compteur de Maelle détaché de « Soleil »");
        assertTerrain(FieldGesture.PAIR_METER, "compteur de Maelle jumelé à « Soleil »");
        assertTerrain(FieldGesture.PAIR_BREAKER, "disjoncteur de Maelle jumelé à « Soleil »");
        assertTerrain(FieldGesture.BREAKER_OPEN, "disjoncteur de Maelle ouvert (fournisseur « Soleil »)");
        assertTerrain(FieldGesture.BREAKER_CLOSE, "disjoncteur de Maelle refermé (fournisseur « Soleil »)");
        assertTerrain(FieldGesture.BREAK_STATION, "poste de « Soleil » démonté");
        assertTerrain(FieldGesture.BREAK_METER, "compteur de Maelle démonté (fournisseur « Soleil »)");
        assertTerrain(FieldGesture.BREAK_BREAKER, "disjoncteur de Maelle démonté (fournisseur « Soleil »)");
        assertTerrain(FieldGesture.BREAK_ANTENNA, "antenne de « Soleil » démontée");
        assertTerrain(FieldGesture.PLACE_STATION, "poste de « Soleil » reposé");
        assertTerrain(FieldGesture.PLACE_ANTENNA, "antenne de « Soleil » reposée");
        assertTerrain(FieldGesture.FOUND_SUPPLIER, "fournisseur « Soleil » fondé au nom de Maelle");
        assertTerrain(FieldGesture.FOUND_OPERATOR, "opérateur « Soleil » fondé au nom de Maelle");
    }

    private static void assertTerrain(FieldGesture geste, String attendu) {
        assertEquals("Sur le terrain : " + attendu,
                phrase(RecordSubject.FIELD_ACTION, "Soleil", "Maelle", geste.name(), 0, ""), geste.name());
    }

    @Test
    void unGesteDeTerrainInconnuResteBrut() {
        String t = phrase(RecordSubject.FIELD_ACTION, "Soleil", "Maelle", "GESTE_FUTUR", 0, "");
        assertTrue(t.startsWith("Sur le terrain : ") && t.contains("GESTE_FUTUR") && t.contains("Maelle")
                && t.contains("Soleil"), t);
    }

    @Test
    void unSujetDeLAvenirSAffichePourCeQuIlEst() {
        String t = RecordText.line(ligne(3, ROBIN, "FUTUR", "Cible", "1", "2", 0, "", "m", -1), PARIS);
        assertTrue(t.contains("FUTUR") && t.contains("Cible") && t.contains("1 → 2"), t);
    }
}
