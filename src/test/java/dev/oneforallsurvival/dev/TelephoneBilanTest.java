package dev.oneforallsurvival.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Le bilan du banc à deux clients : étapes attendues des modes du lot T5, relevés comparés, journal sans pseudo ni canal. */
class TelephoneBilanTest {

    private static final List<String> SOCLE = List.of("duo-op", "duo-pret", "duo-tel-glisser", "duo-configure",
            "duo-attente-configure", "duo-protocole", "duo-releves", "bilan-du-pont", "duo-fin",
            "duo-attente-fin-autre");

    @Test
    void chaqueModeDuLotASesEtapesEtNonCellesDuParcoursParDefaut() {
        Map<String, List<String>> propres = Map.of(
                "duo-echo", List.of("duo-echo-releve", "duo-echo-retrait-vide", "duo-echo-zero", "duo-echo-texte",
                        "duo-echo-photo", "duo-echo-mention", "duo-echo-aime", "duo-echo-reseau", "duo-echo-retrait",
                        "duo-echo-mairie"),
                "duo-ombre", List.of("duo-ombre-releve", "duo-ombre-pseudo", "duo-ombre-canal"),
                "duo-store", List.of("duo-store-releve", "duo-store-pieces"));
        propres.forEach((mode, siennes) -> {
            List<String> attendues = TelephoneBilan.attendues(mode, true, true);
            assertTrue(attendues.containsAll(SOCLE), mode + " : le socle commun, vu " + attendues);
            assertTrue(attendues.containsAll(siennes), mode + " : ses relevés, vu " + attendues);
            assertFalse(attendues.contains("ouverture-1"), mode + " : retombé sur le parcours par défaut");
            propres.forEach((autre, etrangeres) -> {
                if (!autre.equals(mode)) {
                    etrangeres.forEach(e -> assertFalse(attendues.contains(e), mode + " attend " + e + " de " + autre));
                }
            });
        });
    }

    @Test
    void unBilanSansEtapeReussieNommeCeQuiManque() {
        List<String> attendues = TelephoneBilan.attendues("duo-store", true, true);
        assertEquals(attendues, TelephoneBilan.manquantes(attendues, Set.of()));
        assertTrue(TelephoneBilan.manquantes(attendues, Set.copyOf(attendues)).isEmpty());
    }

    @Test
    void seulsLesModesADeuxClientsPublientLeurArretALAutre() {
        for (String mode : List.of("duo", "duo-echo", "duo-ombre", "duo-store")) {
            assertTrue(TelephoneBilan.deuxClients(mode), mode);
        }
        for (String mode : List.of("parcours", "messages", "cagoule", "duolingo")) {
            assertFalse(TelephoneBilan.deuxClients(mode), mode);
        }
    }

    @Test
    void unDrapeauDeRendezVousSeRelitDansLaReponseDeLaConsole() {
        // La réponse « drapeaux » se relit en clés « \w+=valeur » : un tiret couperait le nom, l'autre attendrait sans fin.
        for (String phase : List.of("zero", "texte", "pret-retrait")) {
            for (boolean vu : new boolean[] {false, true}) {
                String drapeau = TelephoneBilan.drapeauDuo("a", "echo", phase, vu);
                assertTrue(drapeau.matches("\\w+"), drapeau);
            }
        }
        assertFalse(TelephoneBilan.drapeauDuo("a", "echo", "texte", false)
                .equals(TelephoneBilan.drapeauDuo("a", "echo", "texte", true)));
        assertFalse(TelephoneBilan.drapeauDuo("a", "echo", "texte", false)
                .equals(TelephoneBilan.drapeauDuo("b", "echo", "texte", false)));
    }

    @Test
    void unReleveSeCompareCleParCle() {
        Map<String, String> lu = Map.of("pieces", "100", "achats", "0", "autre", "x");
        assertEquals(List.of(), TelephoneBilan.ecarts(lu, Map.of("pieces", "100", "achats", "0")));
        assertEquals(List.of("achats : lu 0, attendu 1", "installees : lu rien, attendu []"),
                TelephoneBilan.ecarts(lu, Map.of("pieces", "100", "installees", "[]", "achats", "1")));
    }

    @Test
    void ceQuUneCommandeDOmbreCompareNEntrePasAuJournal() {
        assertEquals("e2etel duo ombre Robin pseudo ***", TelephoneBilan.auJournal("e2etel duo ombre Robin pseudo Corbeau"));
        assertEquals("e2etel duo ombre Maelle canal ***",
                TelephoneBilan.auJournal("e2etel duo ombre Maelle canal \"Quai Nord\""));
        assertEquals("e2etel duo ombre Robin", TelephoneBilan.auJournal("e2etel duo ombre Robin"));
        assertEquals("e2etel duo echo Robin retirer", TelephoneBilan.auJournal("e2etel duo echo Robin retirer"));
        assertEquals("e2etel duo store notes 50", TelephoneBilan.auJournal("e2etel duo store notes 50"));
    }

    @Test
    void leNomRenduParLaLeveeDAnonymatNEntrePasAuJournal() {
        assertEquals("The pseudonym Corbeau belongs to *** (phone 1a2b3c4d…, chosen on 2026-12-04 01:00).",
                TelephoneBilan.auJournal(
                        "The pseudonym Corbeau belongs to Robin (phone 1a2b3c4d…, chosen on 2026-12-04 01:00)."));
        assertEquals("Le pseudo Corbeau est celui de *** (téléphone 1a2b3c4d…).",
                TelephoneBilan.auJournal("Le pseudo Corbeau est celui de Robin (téléphone 1a2b3c4d…)."));
    }

    @Test
    void lesDrapeauxDOmbreSeRelisentParLaConsole() {
        for (String phase : List.of("zero", "choix", "message", "reponse", "absent", "pastille", "lu", "horloge")) {
            for (boolean vu : new boolean[] {false, true}) {
                String drapeau = TelephoneBilan.drapeauDuo("b", "ombre", phase, vu);
                assertTrue(drapeau.matches("\\w+"), drapeau);
            }
        }
        assertTrue(TelephoneBilan.attendues("duo-ombre", true, true).contains("duo-ombre-horloge"));
    }

    @Test
    void lesDrapeauxDuMagasinSeRelisentParLaConsole() {
        for (String phase : java.util.List.of("zero", "achat", "boutique", "annonce", "contact")) {
            for (boolean vu : new boolean[] {false, true}) {
                String drapeau = TelephoneBilan.drapeauDuo("a", "store", phase, vu);
                assertTrue(drapeau.matches("[A-Za-z0-9_]+"), drapeau);
            }
            assertTrue(TelephoneBilan.attendues("duo-store", true, true).contains("duo-store-" + phase), phase);
        }
    }

    @Test
    void uneReponseEntreAuJournalSansAucunUuid() {
        assertEquals("REMETTRE mise=true id=*** cartes=[***:Robin;***:Maelle;] id=1fb3d19ebf08",
                TelephoneBilan.auJournal("REMETTRE mise=true id=0f8b1c2d-1111-4222-8333-944455556666 "
                        + "cartes=[ABCDEF01-2345-6789-ABCD-EF0123456789:Robin;"
                        + "00000000-0000-0000-0000-000000000000:Maelle;] id=1fb3d19ebf08"));
    }
}
