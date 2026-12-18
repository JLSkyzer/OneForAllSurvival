package dev.oneforallsurvival.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Les contrôles du bilan de {@link TelephoneShots}, sans Minecraft : seuils de performance du plan et étapes attendues
 * de chaque mode. Un seuil manqué est un défaut à écrire, jamais à arrondir. {@link #main} rejoue un bilan de
 * performance à partir de chiffres relevés au journal (contrôle des mutations sans relancer le jeu).
 */
final class TelephoneBilan {

    /** Images par seconde pendant l'ouverture : au moins 80 % de celles d'avant. */
    static final double SEUIL_PENDANT = 0.80;
    /** Images par seconde après la fermeture : au moins 90 % de celles d'avant. */
    static final double SEUIL_APRES = 0.90;
    /** Tas après GC, après la fermeture : au plus 64 Mo de plus qu'avant l'ouverture. */
    static final double TAS_MAX_MO = 64;
    /** Tas après GC sur cinq cycles d'ouverture : au plus 20 Mo de plus par ouverture. */
    static final double PAR_OUVERTURE_MAX_MO = 20;

    private static final Pattern COMPARAISON_OMBRE = Pattern.compile("^(e2etel duo ombre \\S+ (?:pseudo|canal)) .+$");
    /** La réponse de {@code /phone ombre qui}, en anglais (serveur dédié) comme en français. */
    private static final Pattern AUTEUR_LEVE = Pattern.compile("(belongs to |est celui de )\\w+");
    private static final Pattern UUID_ECRIT =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private TelephoneBilan() {}

    /**
     * Les seuils manqués (vide si tout tient). Les tas sont en Mo, après GC ; {@code cycles} donne le tas après chacun
     * des cinq cycles, la croissance par ouverture se compte depuis {@code tasApres}, en moyenne et pour chaque
     * ouverture.
     */
    static List<String> perf(double avant, double pendant, double apres, double tasAvant, double tasApres,
            double[] cycles) {
        List<String> manques = new ArrayList<>();
        if (!(avant > 0)) {
            manques.add("seuil-mesure : aucune image comptée avant l'ouverture");
            return manques;
        }
        if (pendant < SEUIL_PENDANT * avant) {
            manques.add(String.format(Locale.ROOT, "seuil-pendant : %.1f img/s pendant, %.1f %% d'avant (%.1f), "
                    + "au moins %.0f %% attendu", pendant, 100 * pendant / avant, avant, 100 * SEUIL_PENDANT));
        }
        if (apres < SEUIL_APRES * avant) {
            manques.add(String.format(Locale.ROOT, "seuil-apres : %.1f img/s après, %.1f %% d'avant (%.1f), "
                    + "au moins %.0f %% attendu", apres, 100 * apres / avant, avant, 100 * SEUIL_APRES));
        }
        if (tasApres - tasAvant > TAS_MAX_MO) {
            manques.add(String.format(Locale.ROOT, "seuil-tas : %+.1f Mo après GC (%.1f puis %.1f), au plus +%.0f Mo",
                    tasApres - tasAvant, tasAvant, tasApres, TAS_MAX_MO));
        }
        if (cycles == null || cycles.length != 5) {
            manques.add("seuil-cycles : " + (cycles == null ? 0 : cycles.length) + " cycle(s) relevé(s), 5 attendus");
        } else {
            double parOuverture = (cycles[4] - tasApres) / 5;
            if (parOuverture > PAR_OUVERTURE_MAX_MO) {
                manques.add(String.format(Locale.ROOT, "seuil-cycles : %+.1f Mo par ouverture sur cinq (%.1f puis "
                        + "%.1f), au plus +%.0f Mo", parOuverture, tasApres, cycles[4], PAR_OUVERTURE_MAX_MO));
            }
            // Chaque ouverture aussi : un saut à une seule ouverture se perdrait dans la moyenne.
            for (int i = 0; i < 5; i++) {
                double avantCycle = i == 0 ? tasApres : cycles[i - 1];
                double pas = cycles[i] - avantCycle;
                if (pas > PAR_OUVERTURE_MAX_MO) {
                    manques.add(String.format(Locale.ROOT, "seuil-ouverture : %+.1f Mo à l'ouverture %d (%.1f puis "
                            + "%.1f), au plus +%.0f Mo", pas, i + 1, avantCycle, cycles[i], PAR_OUVERTURE_MAX_MO));
                }
            }
        }
        return manques;
    }

    /** Les étapes qu'un mode doit avoir réussies, quel que soit le détail de sa composition. */
    static List<String> attendues(String mode, boolean serveur, boolean webAttendu) {
        return switch (mode) {
            case "surnom" -> List.of("sn-regles", "sn-pret", "sn-regard", "sn-avant", "sn-fin");
            case "surnom-relance" -> List.of("sn-regles", "sn-pret", "sn-regard", "sn-relance", "sn-relance-show",
                    "sn-fin");
            case "perf" -> List.of("perf-avant", "perf-tas-avant", "perf-pendant", "perf-apres", "perf-tas-apres",
                    "perf-cycle-5-tas", "perf-bilan");
            case "webdisplays" -> List.of("wd-pad-ouvert", "wd-pad-en-main-gauche", "wd-telephone-deverrouille",
                    "wd-reglages", "wd-pad-encore", "wd-bilan-pont");
            case "reseau" -> List.of("reseau-confirmation-au-clavier", "reseau-antennes-en-service",
                    "reseau-carte-emise", "reseau-verrouille-pas-de-sim", "reseau-deverrouillage-clavier",
                    "reseau-icone-grisee", "reseau-appli-antenne", "reseau-feuille-sim", "reseau-demande-envoyee",
                    "reseau-glisser", "reseau-mode-avion", "reseau-mode-avion-coupe", "reseau-150-blocs",
                    "reseau-300-blocs", "reseau-retour", "reseau-verrouille-operateur", "reseau-icone-vive",
                    "reseau-retirer", "reseau-file-pleine",
                    "reseau-demande-grisee", "reseau-suspendue", "reseau-reactivee", "reseau-desactivee",
                    "reseau-liste-vide", "reseau-largeurs", "bilan-du-pont");
            case "signal" -> webAttendu
                    ? List.of("signal-antennes", "signal-a-glisser", "signal-b-glisser", "signal-mairie-0-a-barres",
                            "signal-mairie-300-b-barres", "signal-lagon-300-b-barres", "signal-coupee-b-barres",
                            "signal-coupee-a-barres", "signal-mode-avion", "signal-mode-avion-coupe", "signal-retirer",
                            "signal-remettre", "bilan-du-pont")
                    : List.of("signal-antennes", "signal-a-glisser", "signal-b-glisser", "signal-mairie-100-a-barres",
                            "signal-coupee-b-barres", "signal-mode-avion", "signal-retirer", "signal-remettre",
                            "signal-appli-antenne", "signal-echap-panneau", "signal-dimension", "bilan-du-pont");
            case "antenne" -> serveur ? List.of("antenne-deverrouillage", "antenne-appli", "antenne-vue-console",
                    "antenne-suspendre", "antenne-reactiver", "antenne-tarif-refuse-enregistrer", "antenne-tarif-enregistrer",
                    "antenne-source-coupee", "antenne-source-retablie", "antenne-rechargement", "antenne-accueil-avant-vue",
                    "bilan-du-pont") : antenneSolo(webAttendu);
            case "appel" -> List.of("appel-correspondant", "appel-lignes", "appel-deverrouillage", "appel-appli",
                    "appel-onglet-recents", "appel-onglet-contacts", "appel-onglet-clavier", "appel-contact-saisie-relue",
                    "appel-contact-enregistrer", "appel-clavier-numero", "appel-bouton-vert", "appel-decroche",
                    "appel-silence", "appel-haut-parleur", "appel-quitter-ecran", "appel-vert-pendant-l-appel",
                    "appel-vert-releve", "appel-fermer-appli", "appel-ile", "appel-raccrocher", "appel-fin-serveur",
                    "appel-entrant", "appel-entrant-verrouille", "appel-refuser", "appel-repondre", "appel-raccrocher-2",
                    "appel-inconnu", "appel-correspondant-sort", "bilan-du-pont");
            case "abonnement-repli" -> List.of("ab-correspondant", "ab-lignes", "ab-deverrouillage", "reseau-largeurs",
                    "ab-feuille", "ab-facturee", "ab-cloture-1", "ab-cloture-2", "ab-impayee", "ab-suspendre",
                    "ab-prepayee", "ab-retirer", "ab-sans-carte", "ab-cartes-mairie", "ab-appli", "ab-onglet-cartes",
                    "ab-panneau-releve", "ab-onglet-tarif", "ab-correspondant-sort", "bilan-du-pont");
            case "store-repli" -> List.of("sr-correspondant", "sr-lignes", "sr-donnees", "sr-deverrouillage", "sr-magasin",
                    "sr-acheter-notes", "sr-acheter-annonces", "sr-acheter-carte", "sr-pieces", "sr-note-ecrite",
                    "sr-note-enregistrer", "sr-note-relue", "sr-note-supprimee", "sr-annonce-publier",
                    "sr-annonce-relue", "sr-contacter", "sr-carte", "sr-avion", "sr-magasin-avion",
                    "sr-correspondant-sort", "bilan-du-pont");
            case "echo-repli" -> List.of("er-correspondant", "er-lignes", "er-donnees", "er-deverrouillage", "er-ouvrir",
                    "er-mention-vue", "er-aimer", "er-jaime-relu", "er-texte", "er-choisir", "er-photo-choisie",
                    "er-publier", "er-publiee-relue", "er-vignette-recue", "er-photo-entiere", "er-supprimer",
                    "er-supprimee-relue", "er-avion", "er-publier-avion", "er-textures-liberees", "er-vers-echo",
                    "er-correspondant-sort", "bilan-du-pont");
            case "ombre-repli" -> List.of("or-correspondant", "or-lignes", "or-donnees", "or-deverrouillage", "or-ouvrir",
                    "or-nom-de-joueur", "or-pseudo", "or-rejoindre", "or-anonymat", "or-envoyer", "or-envoye-relu",
                    "or-quitter", "or-quitte-relu", "or-avion", "or-rejoindre-avion", "or-correspondant-sort",
                    "bilan-du-pont");
            case "clavier" -> List.of("clavier-correspondant", "clavier-lignes", "clavier-pave-code",
                    "clavier-rangee-code", "clavier-numero-au-pave", "clavier-numero-relu", "clavier-entree-du-pave",
                    "clavier-un-seul-appel", "clavier-raccrocher", "clavier-voix", "clavier-correspondant-sort",
                    "bilan-du-pont");
            case "faceid" -> List.of("faceid-correspondant", "faceid-lignes", "faceid-deverrouillage",
                    "faceid-reglages", "faceid-interrupteur", "faceid-code", "faceid-relu-au-serveur",
                    "faceid-batterie-pleine", "faceid-ouverture-visage", "faceid-accueil", "faceid-casque",
                    "faceid-batterie-pleine-casque", "faceid-non-reconnu", "faceid-code-apres-casque", "partage-place",
                    "partage-ouvrir", "partage-envoyer", "partage-accepte", "partage-carte-suspendue",
                    "partage-sans-carte", "faceid-correspondant-sort", "bilan-du-pont");
            case "urgence" -> List.of("urgence-correspondant", "urgence-lignes", "urgence-policier",
                    "urgence-ecran-verrouille", "urgence-bouton", "urgence-police-17", "urgence-policier-decroche",
                    "urgence-active-releve", "urgence-raccrocher", "urgence-deverrouillage", "urgence-clavier",
                    "urgence-entrant", "urgence-repondre", "urgence-raccrocher-2", "urgence-correspondant-sort",
                    "bilan-du-pont");
            case "messages" -> List.of("messages-correspondant", "messages-lignes", "messages-carnet-et-arrivee",
                    "messages-deverrouillage", "messages-appli", "messages-liste-relue", "messages-fil",
                    "messages-champ", "messages-saisie", "messages-entree", "messages-ecrit", "messages-en-direct",
                    "messages-avion", "messages-saisie-2", "messages-non-distribue", "messages-renvoi",
                    "messages-supprimer", "messages-supprimer-confirme", "messages-nouveau",
                    "messages-nouveau-numero", "messages-nouveau-ecrire", "messages-correspondant-sort",
                    "bilan-du-pont");
            // Le banc à deux vrais clients : les mêmes étapes de bilan dans les deux rôles (page MCEF seulement).
            case "duo" -> List.of("duo-op", "duo-pret", "duo-tel-glisser", "duo-configure", "duo-porteur", "duo-messages",
                    "duo-photo", "duo-facetime", "duo-refus", "duo-ecrit", "duo-non-distribue", "duo-photo-sans-reseau",
                    "duo-equipe", "duo-suppression", "duo-hors-ligne", "duo-appareil", "bilan-du-pont", "duo-fin");
            // Les trois modes du lot T5 (les tâches 10 à 12 y ajoutent leurs pas, ici aussi).
            case "duo-echo" -> duoDuLot("duo-echo-releve", "duo-echo-retrait-vide", "duo-echo-zero", "duo-echo-texte",
                    "duo-echo-photo", "duo-echo-mention", "duo-echo-aime", "duo-echo-reseau", "duo-echo-retrait",
                    "duo-echo-mairie");
            case "duo-ombre" -> duoDuLot("duo-ombre-releve", "duo-ombre-pseudo", "duo-ombre-canal", "duo-ombre-zero",
                    "duo-ombre-choix", "duo-ombre-message", "duo-ombre-reponse", "duo-ombre-pastille", "duo-ombre-lu",
                    "duo-ombre-horloge");
            case "duo-store" -> duoDuLot("duo-store-releve", "duo-store-pieces", "duo-store-zero", "duo-store-achat",
                    "duo-store-boutique", "duo-store-annonce", "duo-store-contact");
            // L'abonnement du téléphone (lot T6, tâche 7) : le relevé de départ, puis les phases des deux rôles.
            case "duo-abonnement" -> {
                List<String> l = new ArrayList<>(List.of("duo-abonnement-releve"));
                PHASES_ABONNEMENT.forEach(phase -> l.add("duo-abonnement-" + phase));
                yield duoDuLot(l.toArray(new String[0]));
            }
            // Les soins à deux vrais clients (lot M1, tâche 8) : les pas communs aux deux rôles.
            case "duo-police", "duo-police2" -> List.of("dp-pret", "dp-fin", "dp-attente-fin-autre");
            case "duo-blessures" -> List.of("bl-pret", "duo-protocole", "bl-fin", "bl-attente-fin-autre");
            case "duo-soins" -> List.of("ds-pret", "duo-protocole", "ds-depart", "ds-soin-de-a", "ds-refus-de-a",
                    "ds-bandage-de-b", "ds-interruption", "ds-fin", "ds-attente-fin-autre");
            // Le joueur à terre à deux vrais clients (lot M2, tâche 8).
            // La mairie à deux vrais clients (lot maire M1, tâche 7) : les pas communs aux deux rôles.
            case "duo-mairie" -> List.of("dm-pret", "dm-fin", "dm-attente-fin-autre");
            // Le bureau du maire à deux vrais clients (lot maire M2, tâche 7).
            case "duo-appli-mairie" -> List.of("duo-configure", "duo-protocole", "duo-fin", "duo-attente-fin-autre");
            case "mairie-repli" -> List.of("mr-correspondant", "mr-maire", "mr-deverrouillage", "mr-ouvrir", "mr-confirmer",
                    "mr-annoncer", "mr-registre", "mr-retrait", "mr-echap");
            case "duo-agri" -> List.of("ag-pret", "duo-protocole", "ag-reperer", "ag-fin");
            case "duo-elevage" -> List.of("el-pret", "duo-protocole", "el-reperer", "el-fin");
            case "duo-cave" -> List.of("cv-pret", "duo-protocole", "cv-reperer", "cv-fin");
            case "duo-serre" -> List.of("se-pret", "duo-protocole", "se-reperer", "se-fin");
            case "duo-casino" -> List.of("ca-pret", "duo-protocole", "ca-reperer", "ca-fin");
            case "duo-substances" -> List.of("su-pret", "duo-protocole", "su-origine", "su-fin");
            case "duo-chicha" -> List.of("ch-pret", "duo-protocole", "ch-reperer", "ch-fin");
            case "duo-film-loisirs" -> List.of("fl-pret", "fl-fin");
            case "duo-serrures" -> List.of("sr-pret", "sr-fin", "sr-attente-fin-autre");
            // Le cambriolage à deux vrais clients (lot P5, tâche 7) : les pas communs aux deux rôles.
            case "duo-cambriolage" -> List.of("cb-pret", "duo-protocole", "cb-fin", "cb-attente-fin-autre");
            case "duo-enquete" -> List.of("en-pret", "duo-protocole", "en-fin", "en-attente-fin-autre");
            case "duo-bureau" -> List.of("db-pret", "db-fin", "db-attente-fin-autre");
            // Les réseaux vus par le maire, à deux vrais clients (lot maire M3, tâche 5).
            case "duo-reseaux" -> List.of("dz-pret", "duo-protocole", "dz-fin", "dz-attente-fin-autre");
            case "duo-aterre" -> List.of("da-pret", "duo-protocole", "da-depart", "da-fin", "da-attente-fin-autre");
            // L'hôpital à deux vrais clients (lot M5, tâche 11).
            case "duo-hopital" -> List.of("dh-pret", "duo-protocole", "dh-fin", "dh-attente-fin-autre");
            // Le lit et la pharmacie à deux vrais clients (lot M6, tâche 11).
            case "duo-sejour" -> List.of("ds2-pret", "duo-protocole", "ds2-fin", "ds2-attente-fin-autre");
            // Les cas limites du joueur à terre et le garde-fou au délai réel (lot M2, tâche 11).
            case "duo-paillasse" -> List.of("pp-pret", "duo-protocole", "pp-depart", "pp-echange-releve", "pp-fin",
                    "pp-attente-fin-autre");
            case "duo-aterre-cas" -> List.of("dc-pret", "dc-fin", "dc-attente-fin-autre");
            case "duo-aterre-reel" -> List.of("dr-pret", "dr-fin", "dr-attente-fin-autre");
            // La cagoule à deux vrais clients : les pas communs aux deux rôles (les autres comptent par leur délai).
            case "cagoule" -> List.of("cg-regles", "cg-pret", "cg-regard", "cg-avant", "cg-fin");
            case "film-cagoule" -> List.of("cg-regles", "cg-pret", "cg-regard", "cg-avant", "cg-fin", "cg-film-fin");
            case "cagoule-chat" -> List.of("cc-regles", "cc-pret", "cc-regard", "cc-fin");
            case "messages-photo" -> webAttendu
                    ? List.of("mp-correspondant", "mp-lignes", "mp-donnees", "mp-deverrouillage", "mp-photos-appli",
                            "mp-vignette", "mp-partager", "mp-envoyer", "mp-recue", "mp-avant-enregistrer",
                            "mp-enregistrer", "mp-retrait", "mp-correspondant-sort", "bilan-du-pont")
                    : List.of("mp-correspondant", "mp-lignes", "mp-donnees", "mp-deverrouillage", "mp-photos-appli",
                            "mp-partager", "mp-envoyer", "mp-recue", "mp-avant-enregistrer", "mp-enregistrer",
                            "mp-enregistrer-clic", "mp-retour-au-fil", "mp-retrait", "mp-correspondant-sort",
                            "bilan-du-pont");
            case "photos", "photos-repli" -> {
                List<String> l = new ArrayList<>(List.of("photos-decor", "photos-deverrouillage", "photos-appareil",
                        "photos-viseur-session", "photos-prise-1", "photo-1", "photos-bloc-intact",
                        "photos-bascule-selfie", "photos-prise-2", "photo-2-selfie", "photos-bascule-photo",
                        "photos-prise-3", "photo-3", "photos-echap-viseur", "photos-viseur-ferme", "photos-appli"));
                if (webAttendu) {
                    l.addAll(List.of("photos-grille-relue", "photos-vignette", "photos-visionneuse-relue",
                            "photos-supprimer", "photos-supprimer-confirme", "photos-vignette-2",
                            "photos-retrait-equipe", "photos-retour-grille"));
                } else {
                    l.addAll(List.of("photos-repli-suivante", "photos-repli-supprimer",
                            "photos-repli-supprimer-confirme", "photos-repli-retrait-equipe"));
                }
                l.addAll(List.of("photos-echap-fin", "photos-voir-par-l-equipe", "photos-voir-fermer"));
                // Tâche 12 : l'affichage à quatre tailles de photo.
                l.add("photos-tailles-depot");
                for (String t : List.of("640x360", "1280x720", "1920x1080", "2560x1080")) {
                    l.addAll(List.of("photos-tailles-equipe-" + t, "photos-tailles-equipe-fermer-" + t));
                }
                l.addAll(List.of("photos-tailles-deverrouillage", "photos-tailles-appli"));
                if (webAttendu) {
                    l.add("photos-tailles-relues");
                    for (String t : List.of("2560x1080", "1920x1080", "1280x720", "640x360")) {
                        l.addAll(List.of("photos-tailles-vignette-" + t, "photos-tailles-visionneuse-relue-" + t,
                                "photos-tailles-retour-" + t));
                    }
                } else {
                    l.addAll(List.of("photos-tailles-repli-2560x1080", "photos-tailles-repli-suivante-1920x1080",
                            "photos-tailles-repli-suivante-1280x720", "photos-tailles-repli-suivante-640x360"));
                }
                l.addAll(List.of("photos-tailles-echap", "photos-souris-fin", "bilan-du-pont"));
                yield l;
            }
            case "facetime", "facetime-repli" -> new ArrayList<>(webAttendu ? List.of("ft-correspondant", "ft-lignes", "ft-contact", "ft-deverrouillage", "ft-appli", "ft-contacts", "ft-facetime-compose", "ft-decroche", "ft-camera-de-l-autre-coupee", "ft-camera-de-l-autre", "ft-tete-tournee", "ft-parle", "ft-ma-camera-coupee", "ft-ma-camera-rallumee", "ft-raccroche", "ft-vue-oubliee", "ft-correspondant-sort", "bilan-du-pont") : List.of("ft-correspondant", "ft-lignes", "ft-contact", "ft-deverrouillage", "ft-appli", "ft-clavier", "ft-facetime-compose", "ft-decroche", "ft-camera-de-l-autre-coupee", "ft-camera-de-l-autre", "ft-tete-tournee", "ft-parle", "ft-ma-camera-coupee", "ft-ma-camera-rallumee", "ft-raccroche", "ft-vue-oubliee", "ft-correspondant-sort", "bilan-du-pont"));
            case "facetime-perf" -> {
                List<String> l = new ArrayList<>(List.of("ft-correspondant", "ft-lignes", "ft-contact", "ft-deverrouillage", "ft-appli", webAttendu ? "ft-contacts" : "ft-clavier", "ft-facetime-compose", "ft-decroche", "ft-reglages", "ft-camera-de-l-autre"));
                for (int p = 1; p <= 3; p++) {
                    l.addAll(List.of("ftp-" + p + "-cameras-coupees", "ftp-" + p + "-tas-avant", "ftp-" + p + "-avant", "ftp-" + p + "-cameras-allumees", "ftp-" + p + "-pendant", "ftp-" + p + "-cameras-coupees-2", "ftp-" + p + "-apres", "ftp-" + p + "-tas-apres"));
                }
                l.addAll(List.of("ft-raccroche", "ft-correspondant-sort", "ft-bilan", "bilan-du-pont"));
                yield l;
            }
            case "prise" -> List.of("fil-decor", "fil-prise-posee", "fil-telephone-branche", "fil-connecteur-source",
                    "fil-connecteur-mur", "fil-sans-fil-releve", "fil-bobine-source", "fil-bobine-mur", "fil-en-charge",
                    "fil-en-charge-releve", "fil-cle", "fil-reste-sur-aucun");
            default -> {
                List<String> l = new ArrayList<>(List.of("ouverture-1", "confirmation-au-clavier", "reglages",
                        "mode-avion", "modification-du-code", "ouverture-2", "faux-5-reponse", "blocage",
                        "telephone-hors-main", "reset-equipe-ferme", "ouverture-apres-reset", "bilan-avis-final"));
                if (webAttendu) {
                    l.add("adresse-non-permise");
                }
                if (!serveur) {
                    l.addAll(List.of("batterie-baisse", "brancher", "batterie-remontee", "fin-du-blocage",
                            "effacement-ferme", "reouverture-choix-du-code"));
                    if (webAttendu) {
                        l.addAll(List.of("repli-load-error", "repli-no-ready"));
                    }
                }
                yield l;
            }
        };
    }

    /** Le mode {@code antenne} en monde solo ; la page ajoute les relevés qu'elle seule permet. */
    private static List<String> antenneSolo(boolean web) {
        List<String> l = new ArrayList<>(List.of("antenne-confirmation-au-clavier", "reseau-antennes-en-service",
                "antenne-ligne", "antenne-deverrouillage", "antenne-appli", "antenne-emettre", "antenne-suspendre",
                "antenne-desactiver-confirme", "antenne-tarif-refuse-enregistrer", "antenne-tarif-enregistrer",
                "antenne-seconde-en-service", "antenne-retour", "antenne-appli-2", "antenne-source-coupee",
                "antenne-seconde-coupee", "antenne-icone-grisee", "bilan-du-pont"));
        if (web) {
            l.addAll(List.of("antenne-desactiver-double", "antenne-montants", "antenne-icone-grisee-releve",
                    "antenne-icone-grisee-ok"));
        }
        return l;
    }

    /** Un mode du banc à deux vrais clients : {@code duo} (lot T4) et les modes {@code duo-*} (lot T5). */
    static boolean deuxClients(String mode) {
        return mode.equals("duo") || mode.startsWith("duo-");
    }

    /** Les écarts d'un relevé du serveur à ce qui est attendu, clé par clé (les autres clés relevées sont libres). */
    static List<String> ecarts(Map<String, String> lu, Map<String, String> attendu) {
        return new TreeMap<>(attendu).entrySet().stream()
                .filter(e -> !e.getValue().equals(lu.get(e.getKey())))
                .map(e -> e.getKey() + " : lu " + lu.getOrDefault(e.getKey(), "rien") + ", attendu " + e.getValue())
                .toList();
    }

    /**
     * Une commande ou une réponse de console telle qu'elle entre au journal : le pseudo ou le canal d'Ombre comparé,
     * tout UUID (cartes du socle, par exemple) et le nom rendu par {@code /phone ombre qui} y sont masqués.
     */
    static String auJournal(String texte) {
        String sans = UUID_ECRIT.matcher(COMPARAISON_OMBRE.matcher(texte).replaceFirst("$1 ***")).replaceAll("***");
        return AUTEUR_LEVE.matcher(sans).replaceAll("$1***");
    }

    /**
     * Les phases du mode {@code duo-abonnement}, dans l'ordre : le départ ({@code zero}), le tarif de demain posé par a, un
     * premier minuit, un abonnement payé, un refus, une carte suspendue puis réactivée (deux abonnements payés), la SIM sans
     * nom que b glisse, et le minuit qui la trouve dans le téléphone. Chacune est un drapeau de rendez-vous des deux clients.
     */
    static final List<String> PHASES_ABONNEMENT = List.of("zero", "tarif", "minuit1", "paye", "refus", "suspendue",
            "reactivee", "glisse", "sansnom");

    /**
     * Ce que doit donner un minuit où l'abonné paie tout (ses factures dues, puis celle du jour), calculé sur le relevé
     * d'avant ({@code e2etel duo abonnement}) : chaque facture garde la taxe figée à son émission (celles qui sont dues,
     * lues dans {@code deB}), la nouvelle la taxe en vigueur ; la taxe est arrondie en dessous et va au trésor, le reste
     * à la caisse.
     */
    static Map<String, String> abonnementPaye(Map<String, String> avant) {
        long tarif = Long.parseLong(avant.get("tarif"));
        int taxe = Integer.parseInt(avant.get("taxe"));
        long dueTotal = Long.parseLong(avant.get("dueTotal"));
        long taxeDeLaDette = 0L;
        List<String> taxes = new ArrayList<>(contenu(avant.get("taxes")));
        for (String f : contenu(avant.get("deB"))) {
            String[] champs = f.split(":");
            if ("DUE".equals(champs[2])) {
                taxeDeLaDette += Long.parseLong(champs[1]) * Integer.parseInt(champs[3]) / 100L;
                taxes.add(champs[3]);
            }
        }
        taxes.add(Integer.toString(taxe));
        long taxeDuJour = tarif * taxe / 100L;
        long paye = dueTotal + tarif;
        long versTresor = taxeDeLaDette + taxeDuJour;
        Map<String, String> out = new TreeMap<>();
        out.put("payees", Long.toString(Long.parseLong(avant.get("payees")) + Long.parseLong(avant.get("dues")) + 1L));
        out.put("dues", "0");
        out.put("dueTotal", "0");
        out.put("pieces", Long.toString(Long.parseLong(avant.get("pieces")) - paye));
        out.put("caisse", Long.toString(Long.parseLong(avant.get("caisse")) + paye - versTresor));
        out.put("tresor", Long.toString(Long.parseLong(avant.get("tresor")) + versTresor));
        out.put("taxes", "[" + String.join(";", taxes) + "]");
        return out;
    }

    /** Les éléments d'une liste {@code [a;b]} d'un relevé. */
    private static List<String> contenu(String liste) {
        if (liste == null || liste.length() < 3) {
            return List.of();
        }
        return List.of(liste.substring(1, liste.length() - 1).split(";"));
    }

    /** Les pas d'un mode du lot T5 : le socle commun aux deux rôles, puis les relevés propres au mode. */
    private static List<String> duoDuLot(String... releves) {
        List<String> l = new ArrayList<>(List.of("duo-op", "duo-pret", "duo-tel-glisser", "duo-configure",
                "duo-attente-configure", "duo-protocole"));
        l.addAll(List.of(releves));
        l.addAll(List.of("duo-releves", "bilan-du-pont", "duo-fin", "duo-attente-fin-autre"));
        return l;
    }

    /**
     * Le drapeau d'une phase d'un mode d'appli à deux clients ({@code vu} : celui qui regarde dit l'avoir vue). La
     * réponse « drapeaux » de la console se relit en clés {@code \w+=valeur} : un tiret couperait le nom.
     */
    static String drapeauDuo(String role, String appli, String phase, boolean vu) {
        // Les drapeaux sont relus par « \w+ » : un tiret (duo-appli-mairie) couperait la clé.
        return role + "_" + appli.replace('-', '_') + "_" + phase.replace('-', '_') + (vu ? "_vu" : "");
    }

    /** Les étapes attendues absentes des étapes réussies. */
    static List<String> manquantes(List<String> attendues, Set<String> reussies) {
        return attendues.stream().filter(e -> !reussies.contains(e)).toList();
    }

    /**
     * Relecture : {@code perf <avant> <pendant> <apres> <tas_avant> <tas_apres> <c1> <c2> <c3> <c4> <c5>} (img/s, Mo).
     * Écrit le verdict ; code de sortie 1 si un seuil manque.
     */
    public static void main(String[] args) {
        if (args.length != 11 || !"perf".equals(args[0])) {
            System.out.println("usage : perf avant pendant apres tas_avant tas_apres c1 c2 c3 c4 c5");
            System.exit(2);
        }
        double[] v = new double[10];
        for (int i = 0; i < 10; i++) {
            v[i] = Double.parseDouble(args[i + 1]);
        }
        List<String> manques = perf(v[0], v[1], v[2], v[3], v[4], new double[] {v[5], v[6], v[7], v[8], v[9]});
        System.out.println(manques.isEmpty() ? "perf : tous les seuils tiennent" : "perf : " + manques);
        System.exit(manques.isEmpty() ? 0 : 1);
    }
}
