package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * L'abonnement dans la page (lot T6, tâche 5) : les Réglages et l'appli « Antenne » montrent ce que la vue porte
 * ({@code net.plan}, le régime et les impayés des cartes, la taxe), le régime se lit dans {@code regime}, et rien n'est
 * posé autrement que comme du texte. Les états eux-mêmes se regardent en images (Edge sans fenêtre).
 */
class AbonnementPageTest {

    private static final String TITRE = "Abonnement (lot T6, tâche 5)";

    private static Path ressources() {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        return Paths.get(racine).resolve("assets/oneforallsurvival");
    }

    private static String lire(String chemin) throws IOException {
        return Files.readString(ressources().resolve(chemin), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static String section() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf(TITRE);
        assertTrue(debut > 0, "section de l'abonnement absente");
        int fin = js.indexOf("\n  // -------------------", debut);
        assertTrue(fin > debut, "section sans fin");
        return js.substring(debut, fin);
    }

    /** Le corps d'une fonction du premier niveau de {@code phone.js}. */
    private static String fonction(String js, String nom) {
        int debut = js.indexOf("\n  function " + nom + "(");
        assertTrue(debut >= 0, nom + " absente");
        int fin = js.indexOf("\n  }\n", debut);
        assertTrue(fin > debut, nom + " sans fin");
        return js.substring(debut, fin);
    }

    @Test
    void lesReglagesLisentLePlanDeLaVue() throws IOException {
        String js = lire("html/phone/phone.js");
        assertFalse(js.contains("Prélèvement à venir"), "l'ancien texte d'attente est resté");
        assertFalse(lire("html/phone/index.html").contains("Prélèvement à venir"));
        assertTrue(fonction(js, "paintNet").contains("paintPlan(n.plan)"), "les Réglages ne lisent pas net.plan");
        String s = section();
        for (String texte : new String[] {"' par jour'", "'Prépayée'", "'Gratuite (fondateur)'", "'Demain : '",
                "'Impayé : '", "'Carte suspendue : seules les urgences passent'", "'—'"}) {
            assertTrue(s.contains(texte), "texte absent : " + texte);
        }
        // Le régime vient du champ regime, jamais d'un titulaire vide (leçon du 2026-11-24).
        assertTrue(s.contains(".regime"), "le régime n'est pas lu");
        assertFalse(s.contains(".holder"), "le titulaire ne dit rien du régime");
    }

    @Test
    void lAppliAntenneMontreImpayesRegimeEtTaxe() throws IOException {
        String js = lire("html/phone/phone.js");
        String propre = fonction(js, "cleanAntenna");
        for (String champ : new String[] {"k.regime", "k.unpaid", "k.unpaidText", "v.unpaidTotal", "v.unpaidTotalText",
                "v.taxPercent"}) {
            assertTrue(propre.contains(champ), "champ de la vue non lu : " + champ);
        }
        assertTrue(fonction(js, "paintCardsTab").contains("paintPlanCard(card, c)"), "rien sous les cartes");
        assertTrue(fonction(js, "paintCardsTab").contains("paintPlanTotal(v)"), "pas de total en tête des cartes");
        assertTrue(fonction(js, "paintTariffTab").contains("paintPlanTax(v)"), "pas de taxe dans l'onglet du tarif");
        String s = section();
        for (String texte : new String[] {"'Impayé '", "'Impayés : '", "'Gratuite'", "\\u00a0%'"}) {
            assertTrue(s.contains(texte), "texte absent : " + texte);
        }
        String html = lire("html/phone/index.html");
        int tete = html.indexOf("id=\"ant-cards-head\"");
        int total = html.indexOf("id=\"ant-unpaid\"");
        int liste = html.indexOf("id=\"ant-card-list\"");
        assertTrue(tete > 0 && total > tete && liste > total, "le total n'est pas en tête des cartes");
        int onglet = html.indexOf("id=\"ant-tariff\"");
        int taxe = html.indexOf("id=\"ant-tax\"");
        assertTrue(onglet > 0 && taxe > onglet, "la taxe n'est pas dans l'onglet du tarif");
        assertTrue(html.contains("Taxe téléphone"));
    }

    @Test
    void chaqueElementCherchePorteSonIdentifiant() throws IOException {
        String html = lire("html/phone/index.html");
        List<String> cherches = new ArrayList<>();
        Matcher m = Pattern.compile("\\$\\('([a-z-]+)'\\)").matcher(section());
        while (m.find()) {
            cherches.add(m.group(1));
        }
        for (String id : new String[] {"set-plan", "set-plan-next", "set-plan-due", "set-plan-cut", "ant-unpaid",
                "ant-tax"}) {
            assertTrue(cherches.contains(id), "jamais rempli : " + id);
        }
        for (String id : cherches) {
            assertTrue(html.contains("id=\"" + id + "\""), "élément absent de la page : " + id);
        }
    }

    @Test
    void lesFonctionsSontPrefixeesEtDeclareesUneFois() throws IOException {
        String js = lire("html/phone/phone.js");
        Matcher m = Pattern.compile("\n  function ([A-Za-z0-9_]+)\\(").matcher(section());
        List<String> noms = new ArrayList<>();
        while (m.find()) {
            noms.add(m.group(1));
        }
        assertFalse(noms.isEmpty());
        noms.add("cleanPlan");
        for (String nom : noms) {
            assertTrue(nom.startsWith("paintPlan") || nom.startsWith("plan") || nom.equals("cleanPlan"),
                    "fonction sans préfixe : " + nom);
            // phone.js est une seule IIFE : la dernière déclaration d'un même nom gagne (leçon du 2026-12-04).
            Matcher d = Pattern.compile("function " + nom + "\\s*\\(").matcher(js);
            int fois = 0;
            while (d.find()) {
                fois++;
            }
            assertEquals(1, fois, "déclarations de " + nom);
        }
    }

    @Test
    void toutEstPoseCommeDuTexte() throws IOException {
        String s = section();
        for (String interdit : new String[] {"innerHTML", "outerHTML", "insertAdjacentHTML", "document.write"}) {
            assertFalse(s.contains(interdit), interdit);
        }
        assertTrue(s.contains("textContent"));
    }

    @Test
    void lesMontantsPassentALaLigneSansEtreCoupes() throws IOException {
        String css = lire("html/phone/phone.css");
        for (String selecteur : new String[] {"#row-plan .value", ".ant-line.ant-unpaid", "#ant-unpaid"}) {
            int debut = css.indexOf("\n" + selecteur + " {");
            assertTrue(debut >= 0, "règle absente : " + selecteur);
            String regle = css.substring(debut, css.indexOf('}', debut)).replace(" ", "");
            assertTrue(regle.contains("white-space:normal"), "un montant serait coupé : " + selecteur);
        }
    }

    @Test
    void leFauxServeurMontreUneCarteImpayeeEtUneSuspendue() throws IOException {
        String js = lire("html/phone/phone.js");
        String faux = js.substring(js.indexOf("Faux serveur (#mock)"));
        for (String champ : new String[] {"plan:", "regime:", "unpaid:", "unpaidText:", "unpaidTotal:",
                "unpaidTotalText:", "taxPercent:", "nextTariffText:", "suspended:"}) {
            assertTrue(faux.contains(champ), "le faux serveur n'envoie pas " + champ);
        }
        assertTrue(Pattern.compile("validity: 'ACTIVE', unpaid: [1-9]").matcher(faux).find(), "aucune carte impayée");
        assertTrue(Pattern.compile("validity: 'SUSPENDED', unpaid: [1-9]").matcher(faux).find(),
                "aucune carte suspendue");
    }
}
