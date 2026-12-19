package dev.oneforallsurvival.client.web;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Garde des pages locales : minuscules, CSP hors commentaire, aucune adresse externe, pages du socle présentes. */
class WebResourcesTest {

    static final String CSP =
            "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src mod: 'unsafe-inline'; img-src mod: data:; connect-src 'none'\">";

    /** Seules ces extensions sont lues comme du texte ; les autres fichiers (images…) ne le sont pas. */
    private static final Set<String> TEXTE = Set.of("html", "js", "css", "json", "txt");
    /** Seuls binaires permis (non lus). Toute autre extension est refusée : elle échapperait aux contrôles du texte. */
    private static final Set<String> BINAIRES = Set.of("png", "jpg", "woff2", "ttf");

    private static Path dossier() {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        return Paths.get(racine).resolve("assets/oneforallsurvival/html");
    }

    private static List<Path> fichiers() throws IOException {
        Path d = dossier();
        assertTrue(Files.isDirectory(d), "dossier des pages absent : " + d);
        try (Stream<Path> s = Files.walk(d)) {
            return s.filter(Files::isRegularFile).toList();
        }
    }

    private static String extension(Path f) {
        String nom = f.getFileName().toString();
        int point = nom.lastIndexOf('.');
        return point < 0 ? "" : nom.substring(point + 1).toLowerCase(Locale.ROOT);
    }

    private static List<Path> fichiersTexte() throws IOException {
        return fichiers().stream().filter(f -> TEXTE.contains(extension(f))).toList();
    }

    /** Le texte sans ses commentaires HTML ({@code <!-- … -->}, un commentaire non fermé court jusqu'à la fin). */
    static String horsCommentaires(String html) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < html.length()) {
            int debut = html.indexOf("<!--", i);
            if (debut < 0) {
                sb.append(html, i, html.length());
                break;
            }
            sb.append(html, i, debut);
            int fin = html.indexOf("-->", debut + 4);
            i = fin < 0 ? html.length() : fin + 3;
        }
        return sb.toString();
    }

    /**
     * Tâche 13 du lot T2 : la ligne d'état de l'appli « Antenne » ({@code .ant-status}, quelques secondes au bas de la
     * liste) recouvrait les boutons de la dernière carte : un toucher juste après un geste (« Réactiver » juste après
     * « Suspendre », vu dans un vrai client MCEF) tombait sur elle et rien ne partait. Elle laisse passer les touchers.
     */
    @Test
    void laLigneDEtatDeLAppliNeRetientAucunToucher() throws IOException {
        String regle = regleDuTelephone(".ant-status {");
        assertTrue(regle.replace(" ", "").contains("pointer-events:none"),
                "la ligne d'état de l'appli doit laisser passer les touchers : " + regle);
    }

    /**
     * Revue de la tâche 4b du lot T3 (I1) : le bandeau bref ({@code #toast}), invisible une fois passé, reste posé
     * au-dessus de l'île dynamique et en garde la largeur du dernier message : il avalait les touchers qui ramènent à
     * l'appel. Il les laisse passer.
     */
    @Test
    void leBandeauBrefNeRetientAucunToucher() throws IOException {
        String regle = regleDuTelephone("#toast {");
        assertTrue(regle.replace(" ", "").contains("pointer-events:none"),
                "le bandeau bref doit laisser passer les touchers (l'île est dessous) : " + regle);
    }

    /**
     * Revue de la tâche 4b du lot T3 (mineur 1) : le clavier de l'application Téléphone couvrait l'en-tête, dont la
     * boîte « Accueil » ({@code tel-close}) partait quand même. Sur cet onglet l'en-tête passe devant le clavier.
     */
    @Test
    void leClavierNeCouvrePasLeRetourALAccueil() throws IOException {
        int clavier = profondeur(regleDuTelephone(".tel-pad {"));
        int enTete = profondeur(regleDuTelephone("#phone.tel-keypad .tel-head {"));
        assertTrue(enTete > clavier, "sur le clavier, l'en-tête (" + enTete + ") passe devant lui (" + clavier + ")");
    }

    /** Le texte de la première règle de {@code phone.css} qui commence par {@code selecteur}, accolade comprise. */
    private static String regleDuTelephone(String selecteur) throws IOException {
        String css = Files.readString(dossier().resolve("phone/phone.css"), StandardCharsets.UTF_8);
        int debut = css.indexOf("\n" + selecteur);
        assertTrue(debut >= 0, "règle « " + selecteur + " » absente de phone.css");
        return css.substring(debut + 1, css.indexOf('}', debut));
    }

    private static int profondeur(String regle) {
        Matcher m = Pattern.compile("z-index:\\s*([0-9]+)").matcher(regle);
        assertTrue(m.find(), "z-index absent : " + regle);
        return Integer.parseInt(m.group(1));
    }

    @Test
    void lesPagesDuSocleExistent() {
        Path d = dossier();
        for (String page : new String[] {"web/bridge.js", "web/selftest.html"}) {
            assertTrue(Files.isRegularFile(d.resolve(page)), "page du socle absente : " + page);
        }
    }

    @Test
    void chaqueFichierAUneExtensionConnue() throws IOException {
        Path d = dossier();
        for (Path f : fichiers()) {
            String ext = extension(f);
            assertTrue(TEXTE.contains(ext) || BINAIRES.contains(ext),
                    "extension ni lue en texte ni binaire permise (." + ext + ") : " + d.relativize(f));
        }
    }

    @Test
    void cheminsEnMinuscules() throws IOException {
        Path d = dossier();
        for (Path f : fichiers()) {
            String rel = d.relativize(f).toString().replace('\\', '/');
            assertTrue(rel.equals(rel.toLowerCase(Locale.ROOT)), "chemin non minuscule : " + rel);
        }
    }

    /**
     * Les pages de lore de Killian (html/lore/) sont copiees octet pour octet et n'ont pas de CSP : le plan du lore
     * (« A trancher avant la tache 1 ») choisit de limiter l'exigence de CSP aux pages du mod (socle, telephone,
     * bureau), que nous ecrivons. Ce que la CSP garantit pour elles est garde pour le lore par
     * {@link #lesPagesDeLoreSontAutonomes} : ni script, ni cadre, ni ressource externe.
     */
    private static boolean estPageDeLore(Path f) {
        return dossier().relativize(f).toString().replace('\\', '/').startsWith("lore/");
    }

    @Test
    void chaquePageHtmlDuModPorteLaCsp() throws IOException {
        for (Path f : fichiersTexte()) {
            if (extension(f).equals("html") && !estPageDeLore(f)) {
                String texte = horsCommentaires(Files.readString(f, StandardCharsets.UTF_8));
                assertTrue(texte.contains(CSP), "CSP absente, altérée ou en commentaire : " + f);
            }
        }
    }

    /** Sans CSP, les pages de lore ne doivent de toute facon rien pouvoir charger ni executer. */
    @Test
    void lesPagesDeLoreSontAutonomes() throws IOException {
        int pages = 0;
        for (Path f : fichiersTexte()) {
            if (!extension(f).equals("html") || !estPageDeLore(f)) {
                continue;
            }
            pages++;
            String texte = horsCommentaires(Files.readString(f, StandardCharsets.UTF_8)).toLowerCase(Locale.ROOT);
            for (String interdit : new String[] {"<script", "<iframe", "<object", "<embed", "<link", "<img", "<audio",
                    "<video", "<source", "<form", "@import", "url(", " src=", "javascript:", "//"}) {
                assertFalse(texte.contains(interdit), interdit + " dans " + f);
            }
        }
        assertTrue(pages > 0, "aucune page de lore trouvee");
    }

    @Test
    void uneCspEnCommentaireNeComptePas() {
        assertFalse(horsCommentaires("<head><!-- " + CSP + " --></head>").contains(CSP));
        assertFalse(horsCommentaires("<head><!-- " + CSP).contains(CSP));
        assertTrue(horsCommentaires("<!-- x -->" + CSP + "<!-- y -->").contains(CSP));
    }

    /**
     * Lot T2, tâche 10 : tout texte venu du jeu passe par {@code textContent} ; aucune page du mod n'écrit du HTML depuis
     * une chaîne ni n'évalue du code.
     */
    @Test
    void niHtmlEcritNiCodeEvalue() throws IOException {
        for (Path f : fichiersTexte()) {
            String texte = Files.readString(f, StandardCharsets.UTF_8);
            for (String interdit : new String[] {"innerHTML", "outerHTML", "insertAdjacentHTML", "document.write",
                    "eval(", "new Function"}) {
                assertFalse(texte.contains(interdit), interdit + " dans " + f);
            }
        }
    }

    @Test
    void aucuneAdresseExterne() throws IOException {
        for (Path f : fichiersTexte()) {
            String texte = Files.readString(f, StandardCharsets.UTF_8);
            assertFalse(texte.contains("http://") || texte.contains("https://"), "adresse externe : " + f);
        }
    }
}
