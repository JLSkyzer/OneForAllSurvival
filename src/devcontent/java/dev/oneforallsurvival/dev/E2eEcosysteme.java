package dev.oneforallsurvival.dev;

import com.google.gson.JsonObject;
import dev.oneforallsurvival.client.web.WebBridge;
import dev.oneforallsurvival.client.web.WebFailure;
import dev.oneforallsurvival.client.web.WebScreen;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.client.PhoneClient;
import dev.oneforallsurvival.phone.client.PhoneFallbackScreen;
import dev.oneforallsurvival.phone.client.PhoneWebScreen;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Écho, Ombre et l'App Store dans l'étape « téléphone » de {@link E2eClient} (lot T5, tâche 14 ; développement
 * seulement), contre un serveur dédié avec le pack : {@code Photographe} et {@code Usager} (simulés, cartes de Mairie)
 * jouent les gestes par les vrais paquets ({@link E2eEcosystemeBoutServeur}) ; le vrai client (Dev) ouvre Écho et l'App
 * Store par la page quand il est lancé avec MCEF ({@code -PwithMcef -PsansWebDisplays}), et le dit quand il ne l'est pas.
 *
 * <p>Aucun mouvement d'horloge ici : à la relance, les messages d'Ombre écrits avant l'arrêt ont plus de 24 h parce que
 * le serveur redémarre avec l'horloge d'un jour au moins plus tard ({@code -Pe2eHorloge}).
 */
final class E2eEcosysteme {

    private static final String PHOTOGRAPHE = E2eTelephone.PHOTOGRAPHE;
    private static final String USAGER = E2eTelephone.USAGER;
    private static final String DEV = E2eTelephone.DEV;
    private static final String MAIRIE = E2eTelephone.MAIRIE;
    private static final String PUBLIEE = "phare";
    private static final String RETIREE = "oubli";

    private static String reponse = "";
    private static long dernierReleve;
    private static long puitsAvant;

    @Nullable
    private static JsonObject releve;
    private static boolean releveDemande;
    @Nullable
    private static int[] rectSuivi;
    private static long rectDepuis;

    private E2eEcosysteme() {}

    // --------------------------------------------------------------------------------------------- petites aides

    private static void geste(String legende, String commande, String... attendu) {
        E2eTelephone.pas(legende, () -> reponse = E2eTelephone.rcon(commande), () -> E2eTelephone.ecoule() >= 0.4,
                () -> E2eTelephone.sans(reponse), () -> {
                    E2eTelephone.attendu(reponse, attendu);
                    return E2eTelephone.sans(reponse);
                });
    }

    /** La commande redemandée une fois par seconde jusqu'à ce que la réponse porte les paires attendues. */
    private static void jusqua(double delai, String legende, String commande, String... attendu) {
        E2eTelephone.pasD(delai, legende, () -> {
            reponse = "";
            dernierReleve = 0L;
        }, () -> {
            if (System.nanoTime() - dernierReleve < 1_000_000_000L) {
                return false;
            }
            dernierReleve = System.nanoTime();
            reponse = E2eTelephone.rcon(commande);
            return porte(reponse, attendu);
        }, () -> E2eTelephone.sans(reponse), () -> E2eTelephone.sans(reponse));
    }

    private static boolean porte(String r, String... paires) {
        Map<String, String> lu = E2eTelephone.lire(r);
        for (int i = 0; i < paires.length; i += 2) {
            if (!paires[i + 1].equals(lu.get(paires[i]))) {
                return false;
            }
        }
        return true;
    }

    private static String valeur(String commande, String cle) {
        String r = E2eTelephone.rcon(commande);
        String v = E2eTelephone.lire(r).get(cle);
        if (v == null) {
            throw new IllegalStateException("clé " + cle + " absente de " + E2eTelephone.sans(r));
        }
        return v;
    }

    private static void entreesVerifiees(String quand) {
        E2eTelephone.pas(quand + "Photographe et Usager (simulés) ont leur ligne de Mairie et du réseau", () -> {},
                () -> E2eTelephone.ecoule() >= 0.8, () -> "", () -> {
                    StringBuilder sb = new StringBuilder();
                    for (String qui : new String[] {PHOTOGRAPHE, USAGER}) {
                        Map<String, String> e = E2eTelephone.etatDe(qui);
                        if (!"ACTIVE".equals(e.get("sim")) || !MAIRIE.equals(e.get("operateur"))
                                || E2eTelephone.num(e, "barres") < 1) {
                            throw new IllegalStateException(qui + " : " + e);
                        }
                        sb.append(qui).append(" : ").append(e.get("sim")).append(", ").append(e.get("barres"))
                                .append(" barres ; ");
                    }
                    return sb.toString();
                });
    }

    // --------------------------------------------------------------------------------------------- premier passage

    static void premiere() {
        E2eTelephone.pas("Écho, Ombre, App Store : Photographe (simulé) revient dans l'aire A, son téléphone en main",
                () -> reponse = E2eTelephone.rcon("e2etel entrer " + PHOTOGRAPHE + " " + E2eTelephone.xyz(E2eTelephone.p(8, 0, 6))),
                () -> E2eTelephone.ecoule() >= 0.8, () -> "", () -> E2eTelephone.sans(reponse));
        entreesVerifiees("Écho : ");
        echo();
        ombre();
        boutique();
        pageDeDev("", false);
        E2eTelephone.pas("Écho, Ombre, App Store : relevés avant l'arrêt, puis Photographe se déconnecte", () -> {},
                () -> E2eTelephone.ecoule() >= 0.4, () -> "", () -> {
                    String o = E2eTelephone.rcon("e2etel duo ombre " + PHOTOGRAPHE);
                    E2eTelephone.attendu(o, "pseudo", "true", "canaux", "1", "messages", "2", "siens", "1", "total", "2");
                    String applis = E2eTelephone.rcon("e2etel duo applis " + PHOTOGRAPHE);
                    E2eTelephone.attendu(applis, "installees", "[carte;notes]", "achats", "2", "paye", "48");
                    E2eTelephone.VU.put("t5Puits", E2eTelephone.lire(applis).get("puits"));
                    E2eTelephone.VU.put("t5Pieces", valeur("e2etel duo pieces " + PHOTOGRAPHE, "pieces"));
                    E2eTelephone.VU.put("t5Notes", valeur("e2etel store notes " + PHOTOGRAPHE, "lues"));
                    String parti = E2eTelephone.rcon("e2etel quitter " + PHOTOGRAPHE);
                    E2eTelephone.attendu(parti, "nom", PHOTOGRAPHE);
                    return "Ombre " + E2eTelephone.sans(o) + " ; " + E2eTelephone.sans(applis) + " ; pièces "
                            + E2eTelephone.VU.get("t5Pieces") + " ; notes " + E2eTelephone.VU.get("t5Notes");
                });
    }

    private static void echo() {
        E2eTelephone.pas("Écho : Photographe publie sa première photo avec un texte qui mentionne Usager (vrai paquet) ; pastille chez lui",
                () -> reponse = E2eTelephone.rcon("e2etel echo publier " + PHOTOGRAPHE + " " + PUBLIEE + " "
                        + E2eTelephone.VU.get("t4P1") + " " + USAGER),
                () -> E2eTelephone.ecoule() >= 0.5, () -> "", () -> {
                    E2eTelephone.attendu(reponse, "issue", "OK", "vue", "1", "photo", "true", "pastilles", "[1]");
                    return E2eTelephone.sans(reponse);
                });
        geste("Écho : la mention non vue est à l'accueil d'Usager", "e2etel echo accueil " + USAGER, "echoNonVues", "1");
        geste("Écho : Photographe publie une seconde publication, sans photo (celle que l'équipe retirera)",
                "e2etel echo publier " + PHOTOGRAPHE + " " + RETIREE + " - -", "issue", "OK", "photo", "false");
        jusqua(20, "Écho : Usager lit « Pour toi » : la publication, son auteur, sa photo et sa vignette prête, l'heure à la minute",
                "e2etel echo page " + USAGER + " ALL " + PUBLIEE + " " + PHOTOGRAPHE, "issue", "OK", "presente", "true", "photo",
                "true", "vignette", "true", "jaime", "0", "mienne", "false", "nomOk", "true", "texteOk", "true", "minute", "true");
        geste("Écho : Usager demande la vignette (il n'a pas la photo dans sa galerie)",
                "e2etel echo demander " + USAGER + " " + PUBLIEE + " vignette", "demande", "true");
        E2eTelephone.pasD(20, "Écho : la vignette arrive entière : un JPEG de 480 px et 48 Kio au plus, différent de l'original",
                () -> {
                    reponse = "";
                    dernierReleve = 0L;
                }, () -> {
                    if (System.nanoTime() - dernierReleve < 1_000_000_000L) {
                        return false;
                    }
                    dernierReleve = System.nanoTime();
                    reponse = E2eTelephone.rcon("e2etel echo image " + USAGER + " " + PUBLIEE + " " + E2eTelephone.VU.get("t4Sha1"));
                    return porte(reponse, "complet", "true");
                }, () -> E2eTelephone.sans(reponse), () -> {
                    Map<String, String> r = E2eTelephone.lire(reponse);
                    E2eTelephone.attendu(reponse, "manquants", "0", "identique", "false", "vignettes", r.get("morceaux"));
                    if (E2eTelephone.num(r, "largeur") < 1 || E2eTelephone.num(r, "largeur") > 480
                            || E2eTelephone.num(r, "octets") > 49_152) {
                        throw new IllegalStateException(E2eTelephone.sans(reponse));
                    }
                    E2eTelephone.VU.put("t5Vignette", r.get("sha"));
                    return E2eTelephone.sans(reponse);
                });
        geste("Écho : Usager aime la publication", "e2etel echo aimer " + USAGER + " " + PUBLIEE, "issue", "OK", "jaime", "1",
                "aimee", "true");
        geste("Écho : Usager ouvre « Mentions » : la publication y est",
                "e2etel echo page " + USAGER + " MENTIONS " + PUBLIEE + " " + PHOTOGRAPHE, "issue", "OK", "presente", "true");
        geste("Écho : la pastille de mention est éteinte à l'accueil d'Usager", "e2etel echo accueil " + USAGER, "echoNonVues", "0");
        geste("Écho : Usager a la seconde publication à l'écran", "e2etel echo page " + USAGER + " ALL " + RETIREE + " "
                + PHOTOGRAPHE, "issue", "OK", "presente", "true");
        E2eTelephone.pas("Écho : l'équipe retire la dernière publication de Photographe : l'écran ouvert d'Usager l'apprend, l'auteur est prévenu",
                () -> {
                    E2eTelephone.rcon("e2etel echo recu " + USAGER + " " + RETIREE);
                    E2eTelephone.rcon("e2etel echo recu " + PHOTOGRAPHE + " " + RETIREE);
                    reponse = E2eTelephone.rcon("e2etel duo echo " + PHOTOGRAPHE + " retirer");
                }, () -> E2eTelephone.ecoule() >= 0.8, () -> "", () -> {
                    E2eTelephone.attendu(reponse, "retiree", "true");
                    String lecteur = E2eTelephone.rcon("e2etel echo recu " + USAGER + " " + RETIREE);
                    String auteur = E2eTelephone.rcon("e2etel echo recu " + PHOTOGRAPHE + " " + RETIREE);
                    E2eTelephone.attendu(lecteur, "retraits", "1", "avis", "0");
                    E2eTelephone.attendu(auteur, "avis", "1");
                    return "Usager : " + E2eTelephone.sans(lecteur) + " ; Photographe : " + E2eTelephone.sans(auteur);
                });
        geste("Écho : la publication retirée n'est plus au fil", "e2etel echo page " + USAGER + " ALL " + RETIREE + " "
                + PHOTOGRAPHE, "issue", "OK", "n", "1", "presente", "false");
        geste("Écho : « Moi » de Photographe : sa publication, sienne, un j'aime",
                "e2etel echo page " + PHOTOGRAPHE + " MINE " + PUBLIEE + " " + PHOTOGRAPHE, "issue", "OK", "presente", "true",
                "mienne", "true", "jaime", "1", "aimee", "false");
        geste("Écho : le livre du serveur : une publication avec photo, un j'aime", "e2etel duo echo " + PHOTOGRAPHE,
                "publications", "1", "photos", "1", "jaime", "1");
        geste("Écho : le livre du serveur, côté Usager : un j'aime donné, une mention, aucune non vue", "e2etel duo echo " + USAGER,
                "publications", "0", "aimees", "1", "mentions", "1", "nonVues", "0");
    }

    private static void ombre() {
        geste("Ombre : Photographe choisit son pseudo (vrai paquet)", "e2etel ombre pseudo " + PHOTOGRAPHE + " A", "issue", "OK");
        geste("Ombre : Usager choisit le sien", "e2etel ombre pseudo " + USAGER + " B", "issue", "OK");
        geste("Ombre : Photographe rejoint un canal par son nom", "e2etel ombre rejoindre " + PHOTOGRAPHE, "issue", "OK");
        geste("Ombre : Usager rejoint le même", "e2etel ombre rejoindre " + USAGER, "issue", "OK");
        geste("Ombre : Photographe écrit : pastille chez Usager, à son écran et à son accueil",
                "e2etel ombre envoyer " + PHOTOGRAPHE + " quai " + USAGER, "issue", "OK", "pastilles", "1", "accueilNeuf", "true");
        geste("Ombre : Usager lit : le message sous pseudo, à la minute ; ses paquets ne portent ni UUID, ni nom, ni phone_id de l'auteur",
                "e2etel ombre lire " + USAGER + " " + PHOTOGRAPHE + " quai", "issue", "OK", "canaux", "1", "pseudoOk", "true", "n",
                "1", "present", "true", "auteurOk", "true", "mien", "false", "minute", "true", "temoin", "true", "fuites", "0");
        geste("Ombre : Usager répond : pastille chez Photographe",
                "e2etel ombre envoyer " + USAGER + " reponse " + PHOTOGRAPHE, "issue", "OK", "pastilles", "1", "accueilNeuf", "true");
        geste("Ombre : Photographe lit la réponse, sans rien de son auteur dans ses paquets",
                "e2etel ombre lire " + PHOTOGRAPHE + " " + USAGER + " reponse", "issue", "OK", "n", "2", "present", "true",
                "auteurOk", "true", "mien", "false", "temoin", "true", "fuites", "0");
    }

    private static void boutique() {
        E2eTelephone.pas("App Store : l'équipe publie Notes à 37 cuivres et la Carte à 11 (/phone store publier, console)",
                () -> {
                    E2eTelephone.rcon("phone store publier notes 37");
                    E2eTelephone.rcon("phone store publier carte 11");
                }, () -> E2eTelephone.ecoule() >= 0.5, () -> "", null);
        geste("App Store : le catalogue vu du téléphone de Photographe : les deux applis, ni installées ni payées",
                "e2etel store catalogue " + PHOTOGRAPHE, "issue", "OK", "applis", "[carte:11:false:false;notes:37:false:false]");
        geste("App Store : Photographe ne porte aucune pièce", "e2etel duo pieces " + PHOTOGRAPHE, "pieces", "0");
        geste("App Store : elle reçoit 100 cuivres (comptés comme un don de l'équipe)", "e2etel duo pieces " + PHOTOGRAPHE + " 100",
                "pieces", "100");
        E2eTelephone.pas("App Store : achat de Notes au prix périmé (36) : « Le prix a changé », rien retiré, rien au registre", () -> {
            String avant = E2eTelephone.rcon("e2etel duo applis " + PHOTOGRAPHE);
            E2eTelephone.attendu(avant, "installees", "[]", "achetees", "[]", "achats", "0", "paye", "0");
            puitsAvant = E2eTelephone.num(E2eTelephone.lire(avant), "puits");
            reponse = E2eTelephone.rcon("e2etel store acheter " + PHOTOGRAPHE + " notes 36");
        }, () -> E2eTelephone.ecoule() >= 0.5, () -> "", () -> {
            E2eTelephone.attendu(reponse, "issues", "[PRICE_CHANGED]");
            String apres = E2eTelephone.rcon("e2etel duo applis " + PHOTOGRAPHE);
            E2eTelephone.attendu(apres, "installees", "[]", "achats", "0", "puits", Long.toString(puitsAvant));
            E2eTelephone.attendu(E2eTelephone.rcon("e2etel duo pieces " + PHOTOGRAPHE), "pieces", "100");
            return E2eTelephone.sans(reponse) + " ; " + E2eTelephone.sans(apres);
        });
        achats("App Store : deux paquets d'achat de Notes (37) dans le même tic : un seul achat, 63 cuivres rendus, une ligne au registre, 37 au puits",
                "e2etel store double " + PHOTOGRAPHE + " notes 37 false", "[OK]", "[notes]", 1, 37, 63);
        achats("App Store : deux achats de la Carte (11) dans le même tic, frein oublié entre les deux : payée une fois, le second « déjà installée »",
                "e2etel store double " + PHOTOGRAPHE + " carte 11 true", "[OK;ALREADY]", "[carte;notes]", 2, 48, 52);
        geste("App Store : les deux applis sont à l'accueil de son téléphone", "e2etel store accueil " + PHOTOGRAPHE, "applis",
                "[carte;notes]");
        geste("Notes : Photographe écrit une note de deux lignes (vrais paquets)", "e2etel store note " + PHOTOGRAPHE + " phare",
                "issues", "[OK]");
        geste("Notes : relue par paquet : une note", "e2etel store notes " + PHOTOGRAPHE, "issue", "OK", "n", "1");
    }

    private static void achats(String legende, String commande, String issues, String installees, int lignes, long paye,
            long pieces) {
        E2eTelephone.pas(legende, () -> reponse = E2eTelephone.rcon(commande), () -> E2eTelephone.ecoule() >= 0.5, () -> "", () -> {
            E2eTelephone.attendu(reponse, "issues", issues, "memeTic", "true");
            String applis = E2eTelephone.rcon("e2etel duo applis " + PHOTOGRAPHE);
            E2eTelephone.attendu(applis, "installees", installees, "achetees", installees, "achats", Integer.toString(lignes),
                    "paye", Long.toString(paye), "puits", Long.toString(puitsAvant + paye));
            String porte = E2eTelephone.rcon("e2etel duo pieces " + PHOTOGRAPHE);
            E2eTelephone.attendu(porte, "pieces", Long.toString(pieces));
            return E2eTelephone.sans(reponse) + " ; " + E2eTelephone.sans(applis) + " ; " + E2eTelephone.sans(porte);
        });
    }

    // --------------------------------------------------------------------------------------------- relance

    static void relance() {
        entreesVerifiees("Relance (Écho) : ");
        geste("Relance (Écho) : la publication relue : photo, vignette, un j'aime d'Usager, son auteur",
                "e2etel echo page " + USAGER + " ALL " + PUBLIEE + " " + PHOTOGRAPHE, "issue", "OK", "presente", "true", "photo",
                "true", "vignette", "true", "jaime", "1", "aimee", "true", "nomOk", "true", "texteOk", "true", "nonVues", "0");
        geste("Relance (Écho) : la publication retirée n'est pas revenue : le fil n'en porte qu'une, celle qui reste",
                "e2etel echo page " + USAGER + " ALL " + PUBLIEE + " " + PHOTOGRAPHE, "issue", "OK", "n", "1", "presente", "true");
        geste("Relance (Écho) : la mention est toujours dans « Mentions »",
                "e2etel echo page " + USAGER + " MENTIONS " + PUBLIEE + " " + PHOTOGRAPHE, "issue", "OK", "presente", "true");
        geste("Relance (Écho) : le livre du serveur", "e2etel duo echo " + PHOTOGRAPHE, "publications", "1", "photos", "1", "jaime",
                "1");
        geste("Relance (Écho) : la vignette redemandée", "e2etel echo demander " + USAGER + " " + PUBLIEE + " vignette", "demande",
                "true");
        E2eTelephone.pasD(20, "Relance (Écho) : la vignette relue du disque est celle du premier passage", () -> {
            reponse = "";
            dernierReleve = 0L;
        }, () -> {
            if (System.nanoTime() - dernierReleve < 1_000_000_000L) {
                return false;
            }
            dernierReleve = System.nanoTime();
            reponse = E2eTelephone.rcon("e2etel echo image " + USAGER + " " + PUBLIEE + " "
                    + E2eTelephone.lireFichier().get("t5Vignette"));
            return porte(reponse, "complet", "true");
        }, () -> E2eTelephone.sans(reponse), () -> {
            E2eTelephone.attendu(reponse, "identique", "true", "manquants", "0");
            return E2eTelephone.sans(reponse);
        });
        geste("Relance (Ombre) : les messages de plus de 24 h sont effacés ; pseudo et canal restent",
                "e2etel duo ombre " + PHOTOGRAPHE, "pseudo", "true", "canaux", "1", "messages", "0", "siens", "0", "total", "0");
        geste("Relance (Ombre) : pareil pour Usager", "e2etel duo ombre " + USAGER, "pseudo", "true", "canaux", "1", "messages",
                "0", "total", "0");
        geste("Relance (Ombre) : un nouveau message passe, sous le même pseudo",
                "e2etel ombre envoyer " + PHOTOGRAPHE + " apres " + USAGER, "issue", "OK", "pastilles", "1", "accueilNeuf", "true");
        geste("Relance (Ombre) : Usager ne lit que le nouveau, sans rien de son auteur dans ses paquets",
                "e2etel ombre lire " + USAGER + " " + PHOTOGRAPHE + " apres", "issue", "OK", "canaux", "1", "n", "1", "present",
                "true", "auteurOk", "true", "temoin", "true", "fuites", "0");
        E2eTelephone.pas("Relance (App Store) : applis, achats, registre, puits, pièces et note relus tels qu'à l'arrêt", () -> {},
                () -> E2eTelephone.ecoule() >= 0.4, () -> "", () -> {
                    Map<String, String> f = E2eTelephone.lireFichier();
                    String applis = E2eTelephone.rcon("e2etel duo applis " + PHOTOGRAPHE);
                    E2eTelephone.attendu(applis, "installees", "[carte;notes]", "achetees", "[carte;notes]", "catalogue",
                            "[carte:11;notes:37]", "achats", "2", "paye", "48", "puits", f.get("t5Puits"));
                    String pieces = E2eTelephone.rcon("e2etel duo pieces " + PHOTOGRAPHE);
                    E2eTelephone.attendu(pieces, "pieces", f.get("t5Pieces"));
                    String notes = E2eTelephone.rcon("e2etel store notes " + PHOTOGRAPHE);
                    E2eTelephone.attendu(notes, "issue", "OK", "n", "1", "lues", f.get("t5Notes"));
                    String accueil = E2eTelephone.rcon("e2etel store accueil " + PHOTOGRAPHE);
                    E2eTelephone.attendu(accueil, "applis", "[carte;notes]");
                    return E2eTelephone.sans(applis) + " ; " + E2eTelephone.sans(pieces) + " ; " + E2eTelephone.sans(notes);
                });
        pageDeDev("Relance : ", true);
    }

    // --------------------------------------------------------------------------------------------- le vrai client

    @Nullable
    static PhoneWebScreen web() {
        return E2eTelephone.mc.screen instanceof PhoneWebScreen w ? w : null;
    }

    static boolean telephoneOuvert() {
        return PhoneClient.last().filter(s -> s.lock() == PhoneStatePacket.Lock.UNLOCKED).isPresent()
                && (web() != null || E2eTelephone.mc.screen instanceof PhoneFallbackScreen);
    }

    /**
     * Le vrai client (Dev) reçoit une carte de Mairie pour le téléphone de l'étape des photos (déjà dans sa barre),
     * l'ouvre, puis, dans la page, ouvre Écho (la publication et sa vignette) et l'App Store (les deux applis du
     * catalogue).
     */
    private static void pageDeDev(String quand, boolean relance) {
        E2eTelephone.pas(quand + "Vrai client : Dev, devant Mairie, tient son téléphone et reçoit une carte", () -> {
            E2eTelephone.fermer();
            E2eTelephone.placerJoueur(E2eTelephone.alleeA(), 90, 20);
            E2eTelephone.mc.player.getInventory().selected = Integer.parseInt(E2eTelephone.VU.get("t4DevCase"));
            reponse = E2eTelephone.rcon("e2etel remettre " + MAIRIE + " " + DEV);
        }, () -> E2eTelephone.ecoule() >= 1.0 && E2eTelephone.pres(E2eTelephone.alleeA())
                && E2eTelephone.mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()),
                () -> "main " + E2eTelephone.mc.player.getMainHandItem() + " ; " + reponse, () -> {
                    E2eTelephone.attendu(reponse, "mise", "true");
                    return "carte remise à Dev, téléphone en main";
                });
        geste(quand + "Vrai client : Dev glisse la carte dans le téléphone", "e2etel store devcarte " + DEV, "validite", "ACTIVE");
        E2eTelephone.pasD(15, quand + "Vrai client : Dev ferme le téléphone", () -> E2eTelephone.fermer(),
                () -> E2eTelephone.ecoule() >= 0.8 && "false".equals(E2eTelephone.etatDe(DEV).get("session")),
                () -> "écran " + E2eTelephone.mc.screen, null);
        E2eTelephone.pasD(30, quand + "Vrai client : le téléphone de Dev s'ouvre, déverrouillé, avec du réseau",
                () -> reponse = E2eTelephone.rcon("e2etel photo devouvrir " + DEV),
                () -> E2eTelephone.ecoule() >= 1.5 && telephoneOuvert() && (web() == null || web().pageReady()),
                () -> reponse + " ; écran " + E2eTelephone.mc.screen + " ; état " + PhoneClient.last(), () -> {
                    Map<String, String> e = E2eTelephone.etatDe(DEV);
                    if (!"ACTIVE".equals(e.get("sim")) || E2eTelephone.num(e, "barres") < 1) {
                        throw new IllegalStateException(e.toString());
                    }
                    return "écran " + E2eTelephone.mc.screen.getClass().getSimpleName()
                            + (web() == null ? " (client sans MCEF : Écho et l'App Store ne sont pas ouverts par la page dans ce passage)" : "")
                            + ", " + e.get("barres") + " barres";
                });
        toucher(quand + "Page : Dev touche l'icône d'Écho", "app-echo", "ec-new");
        dansLaPage(quand + "Page : Écho montre la publication de Photographe, sa vignette chargée (480 px au plus)",
                // Les publications des joueurs seulement : les annonces de la mairie (compte vérifié) sont aussi au fil.
                // Elles peuvent pousser la photo sous le bas de l'écran, où sa vignette n'est pas demandée : on y défile.
                "(function(){var a=Array.prototype.slice.call(document.querySelectorAll('#ec-list .ec-post'))"
                        + ".filter(function(p){return !p.querySelector('.ec-check');});"
                        + "var s=document.getElementById('ec-scroll'),ph=document.querySelector('#ec-list .ec-photo');"
                        + "if(s&&ph){s.scrollTop+=ph.getBoundingClientRect().top-s.getBoundingClientRect().top-40;}"
                        + "var i=ph&&ph.querySelector('img');return{n:a.length,"
                        + "auteur:a.some(function(p){return p.querySelector('.ec-name').textContent==='" + PHOTOGRAPHE + "';}),"
                        + "texte:a.some(function(p){return p.querySelector('.ec-text').textContent.indexOf('Essai e2e " + PUBLIEE
                        + "')===0;}),w:i?i.naturalWidth:0};})()",
                x -> x.get("n").getAsInt() == 1 && x.get("auteur").getAsBoolean() && x.get("texte").getAsBoolean()
                        && x.get("w").getAsInt() > 0 && x.get("w").getAsInt() <= 480,
                relance ? "t5_echo_relance" : "t5_echo");
        toucher(quand + "Page : Dev revient à l'accueil", "ec-close", "app-store");
        toucher(quand + "Page : Dev touche l'icône de l'App Store", "app-store", "store-get-notes");
        dansLaPage(quand + "Page : l'App Store montre Notes et la Carte à obtenir, à leurs prix écrits en pièces",
                "{n:!!document.getElementById('store-get-notes'),c:!!document.getElementById('store-get-carte'),"
                        + "pn:" + prixAffiche("notes") + ",pc:" + prixAffiche("carte") + "}",
                x -> x.get("n").getAsBoolean() && x.get("c").getAsBoolean()
                        && enPieces(37).equals(x.get("pn").getAsString()) && enPieces(11).equals(x.get("pc").getAsString()),
                relance ? "t5_store_relance" : "t5_store");
        E2eTelephone.pasD(15, quand + "Vrai client : Dev ferme le téléphone : le serveur ferme la session", () -> E2eTelephone.fermer(),
                () -> E2eTelephone.ecoule() >= 0.8 && "false".equals(E2eTelephone.etatDe(DEV).get("session")),
                () -> "écran " + E2eTelephone.mc.screen, () -> "session fermée");
    }

    /** Le prix que la ligne de {@code appli} montre dans l'App Store de la page (vide si la ligne n'y est pas). */
    private static String prixAffiche(String appli) {
        return "(function(){var b=document.getElementById('store-get-" + appli + "');return b?b.closest('.store-row')"
                + ".querySelector('.store-price').textContent:'';})()";
    }

    /** Un montant comme la page l'écrit : en pièces (37 cuivres se lisent « 3 argent 7 cuivre »). */
    static String enPieces(long cuivres) {
        return CoinMath.format(cuivres).getString();
    }

    /** La commande {@code id} de la page est là et ne bouge plus. */
    private static boolean stable(PhoneWebScreen w, String id) {
        int[] b = w.pageReady() ? w.rects().get(id) : null;
        if (b == null || b[2] <= 0 || b[3] <= 0) {
            rectSuivi = null;
            return false;
        }
        if (!Arrays.equals(b, rectSuivi)) {
            rectSuivi = b.clone();
            rectDepuis = System.nanoTime();
            return false;
        }
        return System.nanoTime() - rectDepuis >= 800_000_000L;
    }

    /** Un vrai clic de souris sur la commande {@code id} de la page, puis {@code attendue} paraît. Sans page : rien. */
    static void toucher(String legende, String id, String attendue) {
        boolean[] clique = new boolean[1];
        E2eTelephone.pasD(20, legende, () -> {
            clique[0] = false;
            rectSuivi = null;
        }, () -> {
            PhoneWebScreen w = web();
            if (w == null) {
                return E2eTelephone.mc.screen instanceof PhoneFallbackScreen;
            }
            if (!clique[0]) {
                if (!stable(w, id)) {
                    return false;
                }
                int[] b = w.rects().get(id);
                double k = w.pageScale() / E2eTelephone.mc.getWindow().getGuiScale();
                Rect f = w.frameRect();
                double x = f.x() + (b[0] + b[2] / 2.0) * k;
                double y = f.y() + (b[1] + b[3] / 2.0) * k;
                w.mouseMoved(x, y);
                w.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
                w.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
                clique[0] = true;
                rectSuivi = null;
                return false;
            }
            return stable(w, attendue);
        }, () -> "écran " + E2eTelephone.mc.screen + (web() == null ? "" : ", mise en page " + web().rects().keySet()),
                () -> web() == null ? "sans page (repli) : non essayé" : "« " + id + " » touché, « " + attendue + " » à l'écran");
    }

    /** La page évalue {@code objet} jusqu'à ce que {@code bon} l'accepte, puis capture. Sans page : rien. */
    static void dansLaPage(String legende, String objet, Predicate<JsonObject> bon, String image) {
        long[] vu = new long[1];
        BooleanSupplier pret = () -> {
            PhoneWebScreen w = web();
            if (w == null) {
                return E2eTelephone.mc.screen instanceof PhoneFallbackScreen;
            }
            if (vu[0] != 0L) {
                return System.nanoTime() - vu[0] >= 1_000_000_000L;
            }
            if (!releveDemande) {
                surveiller(w);
                releveDemande = true;
                releve = null;
                dernierReleve = System.nanoTime();
                executer(w, "(function(){var r=" + objet + ";r.a='essai';window.oneforall.send(r);})();");
                return false;
            }
            boolean accepte = false;
            if (releve != null) {
                try {
                    accepte = bon.test(releve);
                } catch (RuntimeException e) {
                    accepte = false;
                }
            }
            if (accepte) {
                vu[0] = System.nanoTime();
            } else if (System.nanoTime() - dernierReleve >= 500_000_000L) {
                releveDemande = false;
            }
            return false;
        };
        E2eTelephone.pasD(30, legende, () -> {
            releveDemande = false;
            releve = null;
            vu[0] = 0L;
        }, pret, () -> "relevé de la page : " + releve, () -> web() == null ? "sans page (repli) : non essayé"
                : "page : " + releve + " ; capture " + E2eTelephone.capturer(image));
    }

    /** Un script dans la page de l'écran web, par le chemin de l'écran lui-même ({@code WebScreen.run}). */
    private static void executer(PhoneWebScreen w, String script) {
        try {
            Method run = WebScreen.class.getDeclaredMethod("run", String.class);
            run.setAccessible(true);
            run.invoke(w, script);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("script non envoyé à la page : " + e);
        }
    }

    /** Le pont de l'écran entouré d'un témoin qui garde la réponse au relevé sans la transmettre au jeu. */
    private static void surveiller(PhoneWebScreen w) {
        try {
            Field f = WebScreen.class.getDeclaredField("bridge");
            f.setAccessible(true);
            WebBridge vrai = (WebBridge) f.get(w);
            if (!(vrai instanceof Temoin)) {
                f.set(w, new Temoin(vrai));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("pont de la page introuvable : " + e);
        }
    }

    private record Temoin(WebBridge vrai) implements WebBridge {
        @Override
        public void onMessage(JsonObject message) {
            if (message.has("a") && message.get("a").isJsonPrimitive() && "essai".equals(message.get("a").getAsString())) {
                releve = message;
                return;
            }
            vrai.onMessage(message);
        }

        @Override
        public void onFailure(WebFailure failure) {
            vrai.onFailure(failure);
        }
    }
}
