package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.photo.PhoneGallery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Les applications Photos et Appareil photo de la page (lot T4, tâche 6) : ce que la page borne est d'accord avec le
 * jeu et le serveur, chaque élément qu'elle cherche existe, ses zones de toucher sont lisibles par le jeu, ses messages
 * sont ceux que {@link MediaBridgeMessages} relit, et les langues sont complètes en français et en anglais.
 */
class PhotosPageTest {

    private static Path ressources() {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        return Paths.get(racine).resolve("assets/oneforallsurvival");
    }

    private static String lire(String chemin) throws IOException {
        return Files.readString(ressources().resolve(chemin), StandardCharsets.UTF_8);
    }

    private static String section() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf("Application Photos (T4, tâche 6)");
        int fin = js.indexOf("Mise en page envoyée", debut);
        assertTrue(debut > 0 && fin > debut, "section Photos absente");
        return js.substring(debut, fin);
    }

    private static int constante(String js, String nom) {
        Matcher m = Pattern.compile("var " + nom + " = (\\d+);").matcher(js);
        assertTrue(m.find(), nom + " absente de phone.js");
        return Integer.parseInt(m.group(1));
    }

    @Test
    void lesLimitesDeLaPageSontCellesDuJeuEtDuServeur() throws IOException {
        String js = section();
        assertEquals(PhoneGallery.MAX_PER_PHONE, constante(js, "PH_MAX"));
        assertEquals(MediaBridgeMessages.MAX_WANTED, constante(js, "PH_WANT"));
        // La page accepte au moins la plus grosse image que le jeu lui envoie (en base64 : 4 octets pour 3).
        int base64 = (MediaBridgeMessages.MAX_IMAGE_BYTES + 2) / 3 * 4 + "data:image/jpeg;base64,".length();
        assertTrue(constante(js, "PH_SRC_MAX") >= base64, "la page refuserait une image que le jeu envoie");
    }

    @Test
    void laPageNAcceptePasDAdresseSeulementDesDonneesJpeg() throws IOException {
        String js = section();
        Matcher m = Pattern.compile("var PH_SRC_RE = /([^\\n]*)/;").matcher(js);
        assertTrue(m.find());
        assertTrue(m.group(1).startsWith("^data:image\\/jpeg;base64,"), m.group(1));
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("img-src mod: data:"), "la CSP permet une image en data:, jamais une adresse externe");
        assertTrue(!html.contains("img-src mod: data: http"), "pas d'image du réseau externe");
    }

    @Test
    void toutCeQueLaSectionCherchePeutEtreTrouve() throws IOException {
        String html = lire("html/phone/index.html");
        Matcher m = Pattern.compile("\\$\\('([a-z0-9-]+)'\\)").matcher(section());
        int vus = 0;
        while (m.find()) {
            vus++;
            assertTrue(html.contains("id=\"" + m.group(1) + "\""), "id absent de index.html : " + m.group(1));
        }
        assertTrue(vus >= 10, "la section lit bien ses éléments (" + vus + ")");
        for (String id : new String[] {"app-photos", "app-camera", "photos", "ph-viewer", "ph-grid", "pv-img"}) {
            assertTrue(html.contains("id=\"" + id + "\""), id);
        }
    }

    @Test
    void lesZonesDeToucherSontDesIdentifiantsDuJeu() throws IOException {
        String js = section();
        Pattern lisible = Pattern.compile("[a-z0-9-]{1,48}");
        Matcher m = Pattern.compile("add\\('([^']+)'").matcher(js.substring(js.indexOf("function photosRects")));
        int vus = 0;
        while (m.find() && vus < 6) {
            vus++;
            assertTrue(lisible.matcher(m.group(1)).matches(), "identifiant de zone illisible : " + m.group(1));
        }
        assertTrue(vus >= 5, "zones déclarées : " + vus);
        // Les cellules : « ph-cell- » et un rang de 0 à 199, au plus 64 boîtes par message de mise en page.
        assertTrue(lisible.matcher("ph-cell-" + (PhoneGallery.MAX_PER_PHONE - 1)).matches());
        assertTrue(PhoneBridgeMessages.MAX_RECTS >= MediaBridgeMessages.MAX_WANTED + 8,
                "le message de mise en page doit tenir les vignettes visibles et les boutons");
    }

    @Test
    void lesMessagesDeLaPageSontCeuxQueLeJeuRelit() throws IOException {
        String js = section();
        Matcher m = Pattern.compile("send\\(\\{ a: '([A-Za-z]+)'").matcher(js);
        int vus = 0;
        while (m.find()) {
            vus++;
            String a = m.group(1);
            assertTrue(MediaBridgeMessages.isMedia(a), "message inconnu du jeu : " + a);
        }
        assertTrue(vus >= 4, "photoList, photoWant, photoDelete, cameraOpen : " + vus);
        // Exactement les champs du contrat.
        assertTrue(js.contains("send({ a: 'photoDelete', id: id })"));
        assertTrue(js.contains("send({ a: 'photoWant', ids: ids })"));
    }

    /**
     * Une image que le jeu renvoie à l'identique ne repeint rien et ne redemande aucune mise en page : sans cela, une
     * poussée répétée (une par tic, 2026-12-02) réarme sans fin le minuteur de mise en page et la page n'envoie plus jamais
     * la sienne (la visionneuse restait « invisible » pour le jeu).
     */
    @Test
    void uneImageIdentiqueNeRedemandeAucuneMiseEnPage() throws IOException {
        String js = section();
        int image = js.indexOf("raw.kind === 'IMAGE'");
        assertTrue(image > 0);
        String corps = js.substring(image, js.indexOf("raw.kind === 'MISSING'", image));
        int identique = corps.indexOf("phs.images[id] === raw.src");
        assertTrue(identique > 0 && identique < corps.indexOf("keepImage(id, raw.src)"),
                "l'image identique est écartée avant d'être rangée");
        assertTrue(corps.substring(identique, identique + 120).contains("return;"));
    }

    @Test
    void lAppliEntreDansPaintChromeEtLaMiseEnPage() throws IOException {
        String js = lire("html/phone/phone.js");
        int chrome = js.indexOf("function paintChrome()");
        String corps = js.substring(chrome, js.indexOf("// ---", chrome));
        assertTrue(corps.contains("'ph-open'"), "toute nouvelle appli entre dans paintChrome (leçon du 2026-12-01)");
        assertTrue(js.contains("add('app-photos');") && js.contains("add('app-camera');"));
        assertTrue(js.contains("window.phone = {") && js.contains("photos: onPhotos"));
    }

    @Test
    void lesLanguesDuRepliEtDuViseurSontCompletesEnFrancaisEtEnAnglais() throws IOException {
        List<String> cles = List.of("camera.app", "camera.hint", "camera.mode.photo", "camera.mode.selfie",
                "camera.status.saved", "camera.status.full", "camera.status.slow", "camera.status.refused",
                "camera.status.failed", "camera.status.sending", "photos.app", "photos.title", "photos.count",
                "photos.empty", "photos.loading", "photos.missing", "photos.removed", "photos.selfie", "photos.camera",
                "photos.delete", "photos.confirm", "photos.more", "photos.previous", "viewer.title", "viewer.close",
                "viewer.loading", "viewer.missing");
        for (String langue : List.of("fr_fr", "en_us")) {
            JsonObject lang = JsonParser.parseString(lire("lang/" + langue + ".json")).getAsJsonObject();
            for (String cle : cles) {
                String k = "screen.oneforallsurvival.phone." + cle;
                assertTrue(lang.has(k) && !lang.get(k).getAsString().isBlank(), langue + " : clé absente " + k);
            }
            String k = "message.oneforallsurvival.phone.closed.camera_timeout";
            assertTrue(lang.has(k) && !lang.get(k).getAsString().isBlank(), langue + " : " + k);
            assertTrue(!lang.get(k).getAsString().contains("SolarTown"));
        }
        JsonObject fr = JsonParser.parseString(lire("lang/fr_fr.json")).getAsJsonObject();
        assertEquals("Photo retirée par l'équipe", fr.get("screen.oneforallsurvival.phone.photos.removed").getAsString());
        assertEquals("Mémoire pleine", fr.get("screen.oneforallsurvival.phone.camera.status.full").getAsString());
        assertEquals("Attends un peu", fr.get("screen.oneforallsurvival.phone.camera.status.slow").getAsString());
    }

    @Test
    void lesTextesDeLaPageSontEnFrancaisAvecLeursAccents() throws IOException {
        String js = section();
        for (String texte : new String[] {"Photo retirée par l'équipe", "Photo introuvable", "Supprimer la photo ?",
                "Elle sera retirée de ce téléphone.", "Chargement…"}) {
            assertTrue(js.contains(texte), "texte absent de la page : " + texte);
        }
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("Appareil photo") && html.contains(">Photos<") && html.contains("Aucune photo"));
    }
}
