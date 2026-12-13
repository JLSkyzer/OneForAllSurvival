package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.Purse;
import dev.oneforallsurvival.economy.client.StallShopScreen;
import dev.oneforallsurvival.economy.client.TownBoardRenderer;
import dev.oneforallsurvival.economy.client.TownFinancesCache;
import dev.oneforallsurvival.economy.stall.StallShopMenu;
import dev.oneforallsurvival.phone.PhoneRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * L'essai de bout en bout de la mairie (lot maire M1, tâche 6), sur serveur dédié avec le pack. Le maire est un joueur
 * simulé ({@code Maire}, voir {@link E2eMairieServeur}), Dev est le vrai client : il lit les annonces au chat, au tableau
 * et sur Écho (la page), achète à l'étal du maire, reçoit l'alerte de dépense et lit le registre public.
 *
 * <p>Les pas passent par le moteur de l'étape du téléphone ({@link E2eTelephone#pas}), pour que les gestes de la page
 * d'Écho ({@link E2eEcosysteme#toucher}) soient les mêmes.
 *
 * <p>Deux modes. Au passage complet, l'étape est jouée après le trésor : elle ne joue aucun minuit (les jours de paie et
 * de facturation du trésor seraient clos avant l'arrêt), reprend le trésor déjà posé, laisse son total à zéro et réécrit
 * les références que la relance du trésor, de la monnaie et du commerce relisent. Jouée seule
 * ({@code E2E_MAIRIE_SEULE}), elle pose son trésor, joue le minuit (taxe de 5 %) et écrit l'horloge de sa relance dans
 * {@code run-e2e/e2e-mairie.txt}.
 *
 * <p>Lot maire M3 : Dev, maire et sans métier, agit sur les réseaux d'un joueur absent ({@code Passeur}) : plafond, prix,
 * tarif au panneau, antenne démontée, deux suppressions. L'étape rend tout ce qu'elle a pris et ne laisse aucun réseau :
 * les étapes d'électricité et de téléphone comptent les leurs.
 */
final class E2eMairie {

    private static final String FICHIER = "e2e-mairie.txt";
    private static final String MAIRE = "Maire";
    private static final String ABSENT = "Absent";
    private static final String TARD = "Tard";
    private static final String PASSEUR = "Passeur";
    private static final String FOURNISSEUR = "Cale";
    private static final String OPERATEUR = "Balise";
    private static final String MOTIF_RESEAU = "entretenir la jetée";
    private static final String TITRE = "Fête du port";
    private static final String TEXTE = "Rendez-vous samedi au quai.";
    private static final String MOTIF_TAXE = "financer le port";
    private static final String MOTIF_DEPENSE = "réparation du quai";
    private static final String TAXE_TITRE = "Taxe sur les ventes";
    private static final String MOTIF_VERSEMENT = "prime de quai";
    private static final long PRIX = 100L;
    private static final long VERSEMENT = 1000L;
    private static final long SEUIL = 500L;
    private static final long DEUX_JOURS_MIN = 2L * 24 * 60;

    /** Les annonces reçues par Dev au chat : titre et texte. */
    private static final List<String> ANNONCES = new ArrayList<>();
    private static final List<String> ALERTES = new ArrayList<>();
    private static final List<String> LIGNES = new ArrayList<>();
    /** Les avis d'impôt reçus par Dev au chat. */
    private static final List<String> IMPOTS = new ArrayList<>();

    private static BlockPos bureau;
    private static long amendeFixee;
    private static long porteAvantMinuit;
    private static long absentPorte;
    /** Ce qu'Absent porte avant minuit : l'argent de départ d'un nouveau venu en fait partie. */
    private static long absentAvant;

    private static BlockPos depart;
    private static BlockPos m;
    private static GameType modeAvant;
    private static String reponse = "";
    private static long valeurAvant;
    private static int painAvant;
    private static long tresorAvant;
    private static long taxesAvant;
    private static int painsAchetes;
    private static String salaireAvant = "0";
    private static boolean enCours;

    private static String roleAvant = "";
    private static long plafondAvant;
    private static long plafondNeuf;
    private static long lignesAvant;
    private static long passeurPorte;
    private static long dernierTour;

    private E2eMairie() {}

    static void recevoir(Component message) {
        if (message.getContents() instanceof TranslatableContents t) {
            if (E2eMairieServeur.ANNONCE.equals(t.getKey())) {
                ANNONCES.add(message.getString());
            } else if (t.getKey().endsWith("townhall.spend_alert")) {
                ALERTES.add(message.getString());
            } else if (t.getKey().equals("message.oneforallsurvival.townhall.levy")) {
                IMPOTS.add(message.getString());
            }
        }
        for (String ligne : message.getString().split("\n")) {
            if (ligne.startsWith("n° ")) {
                LIGNES.add(ligne);
            }
        }
    }

    static void rangerAvantArret(Minecraft minecraft) {
        if (!enCours || minecraft.player == null) {
            return;
        }
        enCours = false;
        rcon("op " + minecraft.player.getGameProfile().getName());
    }

    // ================================================================================================
    // Outils
    // ================================================================================================

    private static Minecraft mc() {
        return E2eTelephone.mc;
    }

    private static String rcon(String commande) {
        return E2eTelephone.rcon(commande);
    }

    private static String nom() {
        return mc().player.getGameProfile().getName();
    }

    private static Map<String, String> lire(String texte) {
        return E2eTelephone.lire(texte);
    }

    private static Map<String, String> etat() {
        return lire(rcon("e2emairie etat"));
    }

    private static long nombre(Map<String, String> m, String cle) {
        return Long.parseLong(m.get(cle));
    }

    private static void exiger(boolean vrai, String sinon) {
        if (!vrai) {
            throw new IllegalStateException(sinon);
        }
    }

    private static long annoncesAvec(String... morceaux) {
        return ANNONCES.stream().filter(a -> {
            for (String morceau : morceaux) {
                if (!a.contains(morceau)) {
                    return false;
                }
            }
            return true;
        }).count();
    }

    private static BlockPos etal() {
        return m.offset(4, 0, 0);
    }

    private static BlockPos tableau() {
        return m.offset(10, 0, 0);
    }

    private static long valeur() {
        long n = 0;
        for (ItemStack s : mc().player.getInventory().items) {
            n += CoinMath.valueOf(s) + Purse.total(s);
        }
        return n;
    }

    private static int pains() {
        int n = 0;
        for (ItemStack s : mc().player.getInventory().items) {
            if (s.is(Items.BREAD)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static long taxeEncaissee() {
        return nombre(lire(rcon("e2ecommerce comptes")), "sales_tax");
    }

    private static Path fichier() {
        return mc().gameDirectory.toPath().resolve(FICHIER);
    }

    private static Map<String, String> lireFichier() {
        Map<String, String> lu = new LinkedHashMap<>();
        try {
            for (String l : Files.readAllLines(fichier(), StandardCharsets.UTF_8)) {
                int i = l.indexOf('=');
                lu.put(l.substring(0, i), l.substring(i + 1));
            }
        } catch (IOException e) {
            throw new IllegalStateException("fichier de l'etape illisible : " + fichier(), e);
        }
        return lu;
    }

    /** Le registre public du serveur, toutes pages, la ligne la plus récente d'abord. */
    private static List<String> registreServeur() {
        List<String> out = new ArrayList<>();
        int pages = 1;
        for (int p = 1; p <= pages; p++) {
            String r = rcon("e2emairie registre " + p).replace(" FIN_E2E", "");
            int barre = r.indexOf('|');
            pages = Integer.parseInt(lire(r.substring(0, barre)).get("pages"));
            for (String ligne : r.substring(barre + 1).split("\\|\\|")) {
                if (!ligne.isBlank()) {
                    out.add(ligne.trim());
                }
            }
        }
        return out;
    }

    // ================================================================================================
    // Gestes communs aux deux passages
    // ================================================================================================

    private static void preparer(String quand) {
        pas(quand + "Mairie : Dev au-dessus de l'aire de l'étape", () -> {
            E2eTelephone.fermer();
            enCours = true;
            modeAvant = mc().gameMode.getPlayerMode();
            if (depart == null) {
                depart = mc().player.blockPosition();
                m = new BlockPos(depart.getX() + 300, 150, depart.getZ() - 300);
            }
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (m.getX() + 0.5) + " " + (m.getY() + 1) + " " + (m.getZ() + 3.5));
        }, () -> E2eTelephone.ecoule() >= 4.0 && mc().level.getChunkSource().hasChunk(m.getX() >> 4, m.getZ() >> 4)
                && mc().level.getChunkSource().hasChunk((m.getX() + 12) >> 4, m.getZ() >> 4),
                () -> "chunks non recus, joueur en " + mc().player.blockPosition(), () -> "aire en " + m.toShortString());
    }

    /** Dev se met devant l'étal du maire avec {@code PRIX} cuivres, ouvre la vitrine d'un clic droit et achète un lot. */
    private static void acheter(String quand, long taxeAttendue) {
        pas(quand + "Dev, devant l'étal du maire, simple citoyen (l'équipe y ouvre la gestion), reçoit 100 cuivres", () -> {
            E2eTelephone.fermer();
            E2eTelephone.placerJoueur(etal().south(2), 180, 30);
            valeurAvant = valeur();
            painAvant = pains();
            rcon("eco give " + nom() + " " + PRIX + " essai de la mairie");
            rcon("deop " + nom());
        }, () -> E2eTelephone.ecoule() >= 1.5 && E2eTelephone.pres(etal().south(2)) && valeur() == valeurAvant + PRIX
                && !mc().player.hasPermissions(2) && mc().level.getBlockState(etal()).is(EconomyRegistry.MARKET_STALL.get()),
                () -> "valeur " + valeur() + ", bloc " + mc().level.getBlockState(etal()), null);
        pas(quand + "Dev ouvre la vitrine par un clic droit réel (main vide)", () -> {
            for (int i = 8; i >= 0; i--) {
                if (mc().player.getInventory().getItem(i).isEmpty()) {
                    mc().player.getInventory().selected = i;
                    break;
                }
            }
            valeurAvant = valeur();
            tresorAvant = nombre(etat(), "tresor");
            taxesAvant = taxeEncaissee();
            Vec3 point = Vec3.atCenterOf(etal()).add(0, 0, 0.5);
            mc().gameMode.useItemOn(mc().player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(point, Direction.SOUTH, etal(), false));
        }, () -> mc().screen instanceof StallShopScreen s && s.getMenu().saleAvailable(0) >= 1 && E2eTelephone.ecoule() >= 0.8,
                () -> "écran " + mc().screen, null);
        pas(quand + "Dev clique « Acheter » : 4 pains pour 100 cuivres, taxe attendue " + taxeAttendue, () -> {
            StallShopScreen s = (StallShopScreen) mc().screen;
            s.mouseClicked(s.getGuiLeft() + 8 + 154 - 42 - 2 + 21,
                    s.getGuiTop() + StallShopMenu.LIST_Y + (StallShopMenu.ROW_H - 14) / 2 + 7, 0);
        }, () -> pains() == painAvant + 4 && valeur() == valeurAvant - PRIX && E2eTelephone.ecoule() >= 1.0,
                () -> "pains " + pains() + " (avant " + painAvant + "), valeur " + valeur() + " (avant " + valeurAvant + ")", () -> {
                    painsAchetes += 4;
                    long tresor = nombre(etat(), "tresor");
                    long taxe = taxeEncaissee() - taxesAvant;
                    exiger(taxe == taxeAttendue, "taxe encaissee " + taxe + " au lieu de " + taxeAttendue);
                    // Aucun salaire dû à ce moment (le trésor les a réglés, ou la taxe est nulle) : rien ne repart du trésor.
                    exiger(tresor == tresorAvant + taxeAttendue, "tresor " + tresorAvant + " -> " + tresor);
                    E2eTelephone.fermer();
                    rcon("op " + nom());
                    return "achat de 4 pains à " + PRIX + " cuivres : taxe encaissée " + taxe + ", trésor " + tresorAvant + " -> " + tresor;
                });
    }

    private static void finir(String quand) {
        pas(quand + "Mairie : les pains de l'étape retirés, les joueurs simulés sortent, Dev rentre", () -> {
            E2eTelephone.fermer();
            if (painsAchetes > 0) {
                rcon("clear " + nom() + " minecraft:bread " + painsAchetes);
            }
            painsAchetes = 0;
            rcon("e2emairie quitter " + MAIRE);
            rcon("e2emairie quitter " + ABSENT);
            rcon("e2emairie quitter " + TARD);
            rcon("e2emairie quitter " + PASSEUR);
            rcon("gamemode " + modeAvant.getName() + " " + nom());
            rcon("tp " + nom() + " " + (depart.getX() + 0.5) + " " + depart.getY() + " " + (depart.getZ() + 0.5));
        }, () -> E2eTelephone.ecoule() >= 1.5 && E2eTelephone.pres(depart) && mc().player.hasPermissions(2),
                () -> "joueur en " + mc().player.blockPosition(), () -> {
                    enCours = false;
                    return "Dev rentre, opérateur, mode " + modeAvant.getName();
                });
    }

    private static void pas(String legende, Runnable action, java.util.function.BooleanSupplier pret,
            java.util.function.Supplier<String> echec, java.util.function.Supplier<String> succes) {
        E2eTelephone.pas(legende, action, pret, echec, succes);
    }

    // ================================================================================================
    // Premier passage
    // ================================================================================================

    /**
     * @param seule étape jouée seule : minuit joué, pas de références du passage complet à réécrire
     * @param page  l'étape du téléphone a posé l'antenne « Mairie » : Écho est lu dans la page
     */
    static void premierePhase(boolean seule, boolean page) {
        preparer("");
        pas("Mairie : dalle posée, le maire (joueur simulé) entre, le tableau est posé", () -> {
            rcon("fill " + E2eTelephone.xyz(m.offset(-8, -1, -6)) + " " + E2eTelephone.xyz(m.offset(14, -1, 8))
                    + " minecraft:stone");
            // La graine du monde est tirée au sort : un arbre ou un relief à cette hauteur ferait refuser les poses en silence.
            rcon("fill " + E2eTelephone.xyz(m.offset(-8, 0, -6)) + " " + E2eTelephone.xyz(m.offset(14, 4, 8))
                    + " minecraft:air");
            rcon("gamemode survival " + nom());
            // Le frein des annonces automatiques (6 par heure) partait entamé par les étapes précédentes.
            rcon("e2emairie frein");
            // Le maire de l'étape ne doit gagner aucun salaire : sa dette fausserait le rattrapage relu par la relance du
            // trésor (le taux est compté à la seconde, un taux nul ne laisse rien).
            salaireAvant = lire(rcon("e2emairie salaire")).get("maire");
            rcon("eco salary set mayor 0");
            E2eTelephone.placerJoueur(m.offset(0, 0, 5), 180, 10);
            reponse = rcon("e2emairie entrer " + MAIRE + " " + E2eTelephone.xyz(m.offset(0, 0, 2)));
            reponse += rcon("e2emairie tableau " + E2eTelephone.xyz(tableau()));
        }, () -> E2eTelephone.ecoule() >= 2.0 && E2eTelephone.pres(m.offset(0, 0, 5))
                && mc().level.getBlockState(tableau()).is(EconomyRegistry.TOWN_BOARD.get()),
                () -> reponse, () -> {
                    Map<String, String> e = etat();
                    exiger("0".equals(e.get("taxe")) && "0".equals(e.get("demain")), "une taxe est deja la : " + e);
                    VU_ETAT.clear();
                    VU_ETAT.putAll(e);
                    return "départ : taxe 0, " + e.get("lignes") + " ligne(s) au registre, trésor " + e.get("tresor");
                });
        pas("1. L'équipe nomme Maire (/role mayor set, RCON) : annonce automatique au chat de Dev, une ligne au registre", () -> {
            ANNONCES.clear();
            rcon("role mayor set " + MAIRE);
        }, () -> annoncesAvec("Un nouveau maire", MAIRE) == 1 && E2eTelephone.ecoule() >= 1.0,
                () -> "annonces " + ANNONCES, () -> {
                    Map<String, String> e = etat();
                    long ajoutees = nombre(e, "lignes") - nombre(VU_ETAT, "lignes");
                    exiger(ajoutees == 1, ajoutees + " lignes ajoutees");
                    return "chat de Dev : " + ANNONCES.get(0).replace('\n', ' ') + " ; registre +1";
                });
        pas("Le trésor de la ville : celui du passage, sinon le maire le pose", () -> reponse = rcon(
                "e2emairie tresor " + E2eTelephone.xyz(m.offset(-4, 0, 0))),
                () -> E2eTelephone.ecoule() >= 1.0, () -> reponse, () -> {
                    exiger(!"aucune".equals(lire(reponse).get("position")), reponse);
                    return reponse.replace(" FIN_E2E", "");
                });
        pas("Le maire pose son étal : 4 pains pour 100 cuivres, 12 pains au stock", () -> reponse = rcon(
                "e2emairie etal " + E2eTelephone.xyz(etal())),
                () -> E2eTelephone.ecoule() >= 1.0, () -> reponse, () -> {
                    exiger("12".equals(lire(reponse).get("stock")) && "DONE".equals(lire(reponse).get("offre")), reponse);
                    return reponse.replace(" FIN_E2E", "");
                });
        auBureau(seule);
        acheter("2. Le même jour : ", 0L);
        if (seule) {
            minuit();
            acheter("3. Le lendemain : ", 5L);
        }
        reseaux();
        pas("4. Le maire publie « " + TITRE + " » (/townhall announce) : Dev la lit au chat", () -> {
            ANNONCES.clear();
            reponse = rcon("e2emairie commande " + MAIRE + " townhall announce " + TITRE + " | " + TEXTE);
        }, () -> annoncesAvec(TITRE, TEXTE) == 1 && E2eTelephone.ecoule() >= 1.0,
                () -> reponse + " ; annonces " + ANNONCES, () -> "chat de Dev : " + ANNONCES.get(0).replace('\n', ' '));
        pas("4. Absent (joueur simulé, hors ligne à la publication) se connecte : il reçoit l'annonce", () -> reponse =
                rcon("e2emairie entrer " + ABSENT + " " + E2eTelephone.xyz(m.offset(2, 0, 2))),
                () -> E2eTelephone.ecoule() >= 1.5, () -> reponse, () -> {
                    exiger(compte(reponse, TITRE) == 1, reponse);
                    return reponse.replace(" FIN_E2E", "");
                });
        pas("4. Absent se déconnecte puis revient : elle n'est pas redite", () -> {
            rcon("e2emairie quitter " + ABSENT);
            reponse = rcon("e2emairie entrer " + ABSENT + " " + E2eTelephone.xyz(m.offset(2, 0, 2)));
        }, () -> E2eTelephone.ecoule() >= 1.5, () -> reponse, () -> {
            exiger(compte(reponse, TITRE) == 0 && reponse.contains("nom=" + ABSENT), reponse);
            rcon("e2emairie quitter " + ABSENT);
            return reponse.replace(" FIN_E2E", "");
        });
        E2eTelephone.pasD(40, "4. Le tableau de la mairie montre la face « Annonce » (capture)", () ->
                E2eTelephone.placerJoueur(tableau().south(3), 180, -8),
                () -> {
                    var s = TownFinancesCache.get();
                    long ms = Util.getMillis();
                    long dansLaFace = Math.floorMod(ms, TownBoardRenderer.FACE_MILLIS);
                    return E2eTelephone.ecoule() >= 3.0 && E2eTelephone.pres(tableau().south(3)) && s != null
                            && TITRE.equals(s.announcementTitle()) && TownBoardRenderer.announcementFace(ms)
                            && dansLaFace > 2_000L && dansLaFace < 8_000L;
                }, () -> "reçu " + TownFinancesCache.get(),
                () -> "tableau, annonce « " + TownFinancesCache.get().announcementTitle() + " » ; capture "
                        + E2eTelephone.capturer("mairie_tableau_annonce"));
        pas("5. Le maire retire 1000 cuivres du trésor (vrai paquet), motif « " + MOTIF_DEPENSE + " » : Dev, opérateur, est alerté",
                () -> {
                    ALERTES.clear();
                    VU_ETAT.clear();
                    VU_ETAT.putAll(etat());
                    reponse = rcon("e2emairie depense " + MOTIF_DEPENSE);
                }, () -> ALERTES.size() == 1 && E2eTelephone.ecoule() >= 1.0, () -> reponse + " ; alertes " + ALERTES, () -> {
                    Map<String, String> r = lire(reponse);
                    exiger("true".equals(r.get("ouvert")) && "1000".equals(r.get("credite"))
                            && r.get("avant").equals(r.get("apres")), reponse);
                    exiger(ALERTES.get(0).contains(MAIRE) && ALERTES.get(0).contains(MOTIF_DEPENSE), ALERTES.get(0));
                    List<String> lignes = registreServeur();
                    exiger(lignes.stream().filter(l -> l.contains(MOTIF_DEPENSE) && l.contains(MAIRE)).count() == 1,
                            "registre : " + lignes);
                    return "alerte : " + ALERTES.get(0) + " ; registre : "
                            + lignes.stream().filter(l -> l.contains(MOTIF_DEPENSE)).findFirst().orElse("") + " ; " + reponse
                            .replace(" FIN_E2E", "");
                });
        pas("6. Dev, simple citoyen (deop), lit /townhall log : toutes les lignes, dans l'ordre", () -> {
            rcon("deop " + nom());
            LIGNES.clear();
        }, () -> E2eTelephone.ecoule() >= 1.0 && !mc().player.hasPermissions(2), () -> "encore operateur", null);
        pas("6. Dev tape /townhall log, page par page", () -> {
            LIGNES.clear();
            int pages = (registreServeur().size() + 7) / 8;
            for (int p = 1; p <= pages; p++) {
                mc().player.connection.sendCommand("townhall log " + p);
            }
        }, () -> E2eTelephone.ecoule() >= 2.0 && LIGNES.size() == registreServeur().size(),
                () -> "lues " + LIGNES.size() + " sur " + registreServeur().size(), () -> {
                    List<String> serveur = registreServeur();
                    exiger(LIGNES.equals(serveur), "lu " + LIGNES + " ; serveur " + serveur);
                    for (int i = 0; i < serveur.size(); i++) {
                        exiger(serveur.get(i).startsWith("n° " + (serveur.size() - i) + " "), "numero " + serveur.get(i));
                    }
                    for (String attendu : new String[] {MOTIF_TAXE, MOTIF_VERSEMENT, TITRE, MOTIF_DEPENSE}) {
                        exiger(serveur.stream().anyMatch(l -> l.contains(attendu)), "absent du registre : " + attendu);
                    }
                    rcon("op " + nom());
                    return serveur.size() + " ligne(s) lues par un citoyen, numérotées de " + serveur.size()
                            + " à 1 sans trou, identiques au serveur";
                });
        pas("6. L'équipe retire le mandat (/role mayor remove) : annonce ; la taxe de 5 % reste", () -> {
            ANNONCES.clear();
            rcon("e2emairie frein");
            rcon("role mayor remove");
        }, () -> mc().player.hasPermissions(2) && annoncesAvec("Fin de mandat du maire", MAIRE) == 1
                && E2eTelephone.ecoule() >= 1.0, () -> "annonces " + ANNONCES, () -> {
                    Map<String, String> e = etat();
                    exiger("5".equals(e.get("demain")) && (seule ? "5" : "0").equals(e.get("taxe")), e.toString());
                    rcon("eco salary set mayor " + salaireAvant);
                    return "chat de Dev : " + ANNONCES.get(0).replace('\n', ' ') + " ; taxe " + e.get("taxe") + ", demain "
                            + e.get("demain");
                });
        pas("Écho (serveur) : les annonces sont des publications officielles de la Mairie", () -> reponse = rcon("e2emairie echo"),
                () -> E2eTelephone.ecoule() >= 0.5, () -> reponse, () -> {
                    for (String attendu : new String[] {"Un nouveau maire — ", TAXE_TITRE + " — ", TITRE + " — " + TEXTE,
                            "Fin de mandat du maire — "}) {
                        exiger(reponse.contains(attendu), "absent d'Echo : " + attendu + " ; " + reponse);
                    }
                    return "les quatre annonces de l'étape sont sur Écho";
                });
        if (page) {
            echoDansLaPage();
        }
        finir("");
        if (seule) {
            noter(true);
        } else {
            reecrire();
        }
    }

    private static final Map<String, String> VU_ETAT = new LinkedHashMap<>();

    // ================================================================================================
    // Au bureau du maire : Dev, maire, par l'écran (lot M2)
    // ================================================================================================

    private static Map<String, String> bureauDe(String nom) {
        return lire(rcon("e2emairie bureau " + nom));
    }

    private static dev.oneforallsurvival.townhall.client.TownHallScreen ecran() {
        return mc().screen instanceof dev.oneforallsurvival.townhall.client.TownHallScreen s ? s : null;
    }

    private static void clic(String id) {
        var s = ecran();
        var c = s.elementCenter(id).orElseThrow(() -> new IllegalStateException("pas d'element " + id));
        s.mouseClicked(c[0], c[1], 0);
        s.mouseReleased(c[0], c[1], 0);
    }

    /** Ouvre la saisie du bouton {@code id}, l'écrit, la confirme (et la seconde confirmation s'il y en a une). */
    private static void decider(String legende, String onglet, String id, java.util.function.BooleanSupplier fait,
            String... champs) {
        pas(legende + " : onglet, bouton", () -> clic(onglet),
                () -> ecran() != null && ecran().elementCenter(id).isPresent() && E2eTelephone.ecoule() >= 0.8,
                () -> "ecran " + mc().screen, null);
        pas(legende + " : saisie ouverte", () -> clic(id),
                () -> mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskFormScreen
                        && E2eTelephone.ecoule() >= 0.8, () -> "ecran " + mc().screen, null);
        pas(legende + " : saisie validée", () -> {
            var f = (dev.oneforallsurvival.townhall.client.DeskFormScreen) mc().screen;
            for (int i = 0; i < champs.length; i += 2) {
                f.write(champs[i], champs[i + 1]);
            }
            int[] c = f.buttonCenter("confirm");
            f.mouseClicked(c[0], c[1], 0);
        }, () -> (mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskConfirmScreen || ecran() != null)
                && E2eTelephone.ecoule() >= 0.8, () -> "ecran " + mc().screen, null);
        pas(legende, () -> {
            if (mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskConfirmScreen k) {
                int[] c = k.buttonCenter("confirm");
                k.mouseClicked(c[0], c[1], 0);
            }
        }, () -> fait.getAsBoolean() && ecran() != null && E2eTelephone.ecoule() >= 1.0,
                () -> "ecran " + mc().screen + " ; " + bureauDe(nom()), null);
    }

    private static void auBureau(boolean seule) {
        pas("2. Absent (joueur simulé) entre puis sort : connu du serveur, hors ligne pour la suite", () -> {
            reponse = rcon("e2emairie entrer " + ABSENT + " " + E2eTelephone.xyz(m.offset(2, 0, 2)));
            rcon("e2emairie quitter " + ABSENT);
        }, () -> E2eTelephone.ecoule() >= 1.5, () -> reponse, null);
        pas("2. L'équipe nomme Dev maire (le vrai client), qui n'est plus opérateur : annonce automatique", () -> {
            ANNONCES.clear();
            bureau = position(lire(rcon("e2emairie tresor " + E2eTelephone.xyz(m.offset(-4, 0, 0)))).get("position")
                    .replace(',', ' '));
            rcon("role mayor set " + nom());
        }, () -> annoncesAvec("Un nouveau maire", nom()) == 1 && E2eTelephone.ecoule() >= 1.0,
                () -> "annonces " + ANNONCES, () -> "bureau en " + bureau.toShortString());
        pas("2. Dev devant le Bureau du maire, simple citoyen", () -> {
            E2eTelephone.fermer();
            rcon("execute in minecraft:overworld run fill " + E2eTelephone.xyz(bureau.offset(-1, -1, 1)) + " "
                    + E2eTelephone.xyz(bureau.offset(1, -1, 3)) + " minecraft:stone replace minecraft:air");
            E2eTelephone.placerJoueur(bureau.south(2), 180, 30);
            rcon("deop " + nom());
        }, () -> E2eTelephone.ecoule() >= 2.0 && E2eTelephone.pres(bureau.south(2)) && !mc().player.hasPermissions(2)
                && mc().level.getBlockState(bureau).is(EconomyRegistry.TREASURY.get()),
                () -> "joueur en " + mc().player.blockPosition() + ", bloc " + mc().level.getBlockState(bureau), null);
        pas("2. Dev ouvre le bureau par un clic droit réel (main vide)", () -> {
            for (int i = 8; i >= 0; i--) {
                if (mc().player.getInventory().getItem(i).isEmpty()) {
                    mc().player.getInventory().selected = i;
                    break;
                }
            }
            Vec3 point = Vec3.atCenterOf(bureau).add(0, 0, 0.5);
            mc().gameMode.useItemOn(mc().player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(point, Direction.SOUTH, bureau, false));
        }, () -> ecran() != null && E2eTelephone.ecoule() >= 1.0, () -> "ecran " + mc().screen,
                () -> "écran du bureau ouvert");
        decider("2. Taxe sur les ventes à 5 % par l'écran, « " + MOTIF_TAXE + " »", "tab.taxes", "change.0",
                () -> "5".equals(etat().get("demain")) && annoncesAvec(TAXE_TITRE, "5 %", MOTIF_TAXE) == 1,
                "value", "5", "reason", MOTIF_TAXE);
        if (seule) {
            decider("2. Impôt à 2 % par l'écran", "tab.taxes", "change.3",
                    () -> "2".equals(bureauDe(nom()).get("impotDemain")), "value", "2", "reason", MOTIF_TAXE);
            pas("2. Barème : le montant en vigueur de la première amende est relevé",
                    () -> amendeFixee = nombre(bureauDe(nom()), "amende") + 10L, () -> E2eTelephone.ecoule() >= 0.5,
                    () -> "", () -> "nouveau montant " + amendeFixee);
            pas("2. Barème : la première amende change par l'écran : saisie ouverte", () -> clic("change.6"),
                    () -> mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskFormScreen
                            && E2eTelephone.ecoule() >= 0.8, () -> "ecran " + mc().screen, null);
            pas("2. Barème : saisie validée", () -> {
                var f = (dev.oneforallsurvival.townhall.client.DeskFormScreen) mc().screen;
                f.write("value", Long.toString(amendeFixee));
                f.write("reason", MOTIF_TAXE);
                int[] c = f.buttonCenter("confirm");
                f.mouseClicked(c[0], c[1], 0);
            }, () -> (mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskConfirmScreen || ecran() != null)
                    && E2eTelephone.ecoule() >= 0.8, () -> "ecran " + mc().screen, null);
            pas("2. Barème : montant du lendemain enregistré", () -> {
                if (mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskConfirmScreen k) {
                    int[] c = k.buttonCenter("confirm");
                    k.mouseClicked(c[0], c[1], 0);
                }
            }, () -> bureauDe(nom()).get("amendeDemain").equals(Long.toString(amendeFixee)) && ecran() != null
                    && E2eTelephone.ecoule() >= 1.0, () -> bureauDe(nom()).toString(), null);
        }
        pas("3. Le trésor reçoit " + VERSEMENT + " cuivres (console), à verser", () -> {
            tresorAvant = nombre(etat(), "tresor");
            rcon("eco treasury give " + VERSEMENT + " Fonds de la ville");
        }, () -> E2eTelephone.ecoule() >= 1.5, () -> "", () -> "trésor " + tresorAvant + " -> " + etat().get("tresor"));
        // Au passage complet, des salaires dus (essai du trésor) sont réglés dès qu'un fonds arrive : on complète.
        pas("3. Les salaires dus réglés, le trésor est complété", () -> {
            long manque = tresorAvant + VERSEMENT - nombre(etat(), "tresor");
            if (manque > 0L) {
                rcon("eco treasury give " + manque + " Fonds de la ville");
            }
        }, () -> E2eTelephone.ecoule() >= 1.5 && nombre(etat(), "tresor") == tresorAvant + VERSEMENT,
                () -> etat().toString(), () -> "trésor " + etat().get("tresor"));
        decider("3. Dev verse " + VERSEMENT + " à Absent, hors ligne, par l'écran : ils l'attendent", "tab.treasury", "pay",
                () -> nombre(bureauDe(ABSENT), "attente") == VERSEMENT && nombre(etat(), "tresor") == tresorAvant,
                "name", ABSENT, "amount", Long.toString(VERSEMENT), "reason", MOTIF_VERSEMENT);
        pas("L'écran fermé, Dev de nouveau opérateur ; l'équipe nomme Maire de nouveau", () -> {
            E2eTelephone.fermer();
            ANNONCES.clear();
            rcon("op " + nom());
            rcon("role mayor set " + MAIRE);
        }, () -> annoncesAvec("Un nouveau maire", MAIRE) == 1 && mc().player.hasPermissions(2)
                && E2eTelephone.ecoule() >= 1.0, () -> "annonces " + ANNONCES, null);
    }

    // ================================================================================================
    // Les réseaux d'un autre, vus et touchés par le maire (lot maire M3)
    // ================================================================================================

    private static BlockPos posteDuPasseur() {
        return m.offset(-6, 0, 6);
    }

    private static BlockPos antenneDuPasseur() {
        return m.offset(6, 0, 6);
    }

    /**
     * Ce qui borne le minage tenu de l'antenne, lu à l'instant (échec comme réussite) : un minage de dureté 5 sans outil
     * adapté demande 150 tics, donc 7,5 s à 20 tics par seconde ; la marge sur le délai du pas ne tient qu'à la cadence
     * du serveur et à ce qui ralentit le joueur.
     */
    private static String diagnosticMinage() {
        var joueur = mc().player;
        var etat = mc().level.getBlockState(antenneDuPasseur());
        StringBuilder effets = new StringBuilder();
        for (var effet : joueur.getActiveEffects()) {
            effets.append(effet.getEffect().getDescriptionId()).append('x').append(effet.getAmplifier()).append(' ');
        }
        String cadence;
        try {
            cadence = rcon("forge tps").replace("\n", " | ");
        } catch (RuntimeException e) {
            cadence = "(" + e.getMessage() + ")";
        }
        return "vitesse de minage " + joueur.getDigSpeed(etat, antenneDuPasseur()) + ", au sol " + joueur.onGround()
                + ", mode " + mc().gameMode.getPlayerMode() + ", vie " + joueur.getHealth() + ", main "
                + joueur.getMainHandItem() + ", case " + joueur.getInventory().selected + ", écran " + mc().screen
                + ", effets [" + effets + "], progression client " + etat.getDestroyProgress(joueur, mc().level,
                        antenneDuPasseur()) + ", serveur : " + cadence;
    }

    private static Map<String, String> fournisseur() {
        return lire(rcon("e2emairie fournisseur " + FOURNISSEUR));
    }

    private static Map<String, String> operateur() {
        return lire(rcon("e2emairie operateur " + OPERATEUR));
    }

    private static List<String> liste(String entreCrochets) {
        String contenu = entreCrochets.substring(1, entreCrochets.length() - 1);
        return contenu.isEmpty() ? List.of() : List.of(contenu.split(";"));
    }

    /** La ligne de ce réseau sur la page affichée de l'onglet Réseaux, ou -1 (la vue de l'écran, lue telle quelle). */
    private static int rang(String reseau) {
        var s = ecran();
        if (s == null) {
            return -1;
        }
        try {
            var champ = s.getClass().getDeclaredField("networks");
            champ.setAccessible(true);
            var vue = (dev.oneforallsurvival.townhall.desk.TownDeskView.Networks) champ.get(s);
            for (int i = 0; vue != null && i < vue.entries().size(); i++) {
                if (vue.entries().get(i).name().equals(reseau)) {
                    return i;
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return -1;
    }

    /** L'onglet Réseaux à la page qui montre ce réseau : « Suivant » tant qu'il n'y est pas. */
    private static void trouver(String legende, String reseau) {
        pas(legende, () -> clic("tab.networks"), () -> {
            if (rang(reseau) >= 0) {
                return E2eTelephone.ecoule() >= 1.0;
            }
            long ms = Util.getMillis();
            if (ecran() != null && ms - dernierTour > 1_500L && E2eTelephone.ecoule() >= 1.5) {
                dernierTour = ms;
                if (ecran().elementCenter("next").isPresent()) {
                    clic("next");
                }
            }
            return false;
        }, () -> "ecran " + mc().screen + ", " + reseau + " introuvable", null);
    }

    private static void ouvrirBureau(String legende) {
        pas(legende + " : devant le bureau", () -> {
            E2eTelephone.fermer();
            E2eTelephone.placerJoueur(bureau.south(2), 180, 30);
        }, () -> E2eTelephone.ecoule() >= 1.5 && E2eTelephone.pres(bureau.south(2))
                && mc().level.getBlockState(bureau).is(EconomyRegistry.TREASURY.get()),
                () -> "joueur en " + mc().player.blockPosition(), null);
        pas(legende + " : clic droit, main vide", () -> {
            mainVide();
            Vec3 point = Vec3.atCenterOf(bureau).add(0, 0, 0.5);
            mc().gameMode.useItemOn(mc().player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(point, Direction.SOUTH, bureau, false));
        }, () -> ecran() != null && E2eTelephone.ecoule() >= 1.0, () -> "ecran " + mc().screen, null);
    }

    private static void mainVide() {
        for (int i = 8; i >= 0; i--) {
            if (mc().player.getInventory().getItem(i).isEmpty()) {
                mc().player.getInventory().selected = i;
                return;
            }
        }
    }

    /** Écrit les champs de la saisie ouverte et clique « confirmer ». */
    private static void valider(String... champs) {
        var f = (dev.oneforallsurvival.townhall.client.DeskFormScreen) mc().screen;
        for (int i = 0; i < champs.length; i += 2) {
            f.write(champs[i], champs[i + 1]);
        }
        int[] c = f.buttonCenter("confirm");
        f.mouseClicked(c[0], c[1], 0);
    }

    private static void confirmer() {
        var k = (dev.oneforallsurvival.townhall.client.DeskConfirmScreen) mc().screen;
        int[] c = k.buttonCenter("confirm");
        k.mouseClicked(c[0], c[1], 0);
    }

    private static void saisie(String legende, java.util.function.Supplier<String> id) {
        pas(legende, () -> clic(id.get()),
                () -> mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskFormScreen
                        && E2eTelephone.ecoule() >= 0.8, () -> "ecran " + mc().screen, null);
    }

    private static boolean confirmationOuverte() {
        return mc().screen instanceof dev.oneforallsurvival.townhall.client.DeskConfirmScreen
                && E2eTelephone.ecoule() >= 0.8;
    }

    /** Suppression en deux temps d'un réseau, par l'écran du bureau. */
    private static void supprimer(String reseau, java.util.function.BooleanSupplier parti) {
        trouver("7. Réseaux : la ligne de « " + reseau + " »", reseau);
        saisie("7. « " + reseau + " » : « Supprimer », la saisie du motif s'ouvre", () -> "remove." + rang(reseau));
        pas("7. « " + reseau + " » : motif écrit, la confirmation vient du serveur", () -> valider("reason", MOTIF_RESEAU),
                E2eMairie::confirmationOuverte, () -> "ecran " + mc().screen, null);
        pas("7. « " + reseau + " » : suppression confirmée", E2eMairie::confirmer,
                () -> parti.getAsBoolean() && ecran() != null && E2eTelephone.ecoule() >= 1.0,
                () -> "ecran " + mc().screen, () -> "« " + reseau + " » n'existe plus");
    }

    private static dev.oneforallsurvival.phone.net.client.OperatorPanelScreen antenne() {
        return mc().screen instanceof dev.oneforallsurvival.phone.net.client.OperatorPanelScreen s ? s : null;
    }

    /** Les champs visibles du panneau de l'antenne, du haut vers le bas (le motif est le premier). */
    private static List<net.minecraft.client.gui.components.EditBox> champs() {
        return mc().screen.children().stream()
                .filter(c -> c instanceof net.minecraft.client.gui.components.EditBox e && e.visible)
                .map(c -> (net.minecraft.client.gui.components.EditBox) c)
                .sorted(java.util.Comparator
                        .comparingInt((net.minecraft.client.gui.components.EditBox e) -> e.getY()))
                .toList();
    }

    private static void clicEn(double[] c) {
        exiger(c != null, "element absent du panneau de l'antenne");
        mc().screen.mouseClicked(c[0], c[1], 0);
        if (mc().screen != null) {
            mc().screen.mouseReleased(c[0], c[1], 0);
        }
    }

    private static void taper(String texte) {
        for (char c : texte.toCharArray()) {
            mc().screen.charTyped(c, 0);
        }
    }

    /**
     * Passeur (joueur simulé) fonde « Cale » et « Balise » puis part. Dev, maire et sans métier d'ingénieur (décision 4 du
     * lot), agit sur les deux réseaux par ses vrais gestes ; chacun s'inscrit une fois au registre ; Passeur lit ses avis
     * à son retour. Le grade, le métier, l'opérateur, l'inventaire et le plafond sont rendus, aucun réseau ne reste.
     */
    private static void reseaux() {
        pas("7. Passeur (joueur simulé), ingénieur le temps de fonder : poste « " + FOURNISSEUR + " » et antenne « "
                + OPERATEUR + " » à son nom, puis il s'en va", () -> {
            exiger("false".equals(fournisseur().get("existe")) && "false".equals(operateur().get("existe")),
                    "les reseaux de l'etape existent deja");
            reponse = rcon("e2emairie entrer " + PASSEUR + " " + E2eTelephone.xyz(m.offset(-2, 0, 2)));
            rcon("role set " + PASSEUR + " ingenieur");
            reponse = rcon("e2emairie reseaux " + PASSEUR + " " + E2eTelephone.xyz(posteDuPasseur()) + " "
                    + E2eTelephone.xyz(antenneDuPasseur()) + " " + FOURNISSEUR + " " + OPERATEUR);
            rcon("role set " + PASSEUR + " citoyen");
            rcon("e2emairie quitter " + PASSEUR);
        }, () -> E2eTelephone.ecoule() >= 2.0, () -> reponse, () -> {
            Map<String, String> r = lire(reponse);
            exiger("true".equals(r.get("fournisseur")) && "true".equals(r.get("operateur"))
                    && "true".equals(r.get("prixFixe")), reponse);
            exiger(PASSEUR.equals(fournisseur().get("fondateur")) && PASSEUR.equals(operateur().get("fondateur")),
                    fournisseur() + " " + operateur());
            return reponse.replace(" FIN_E2E", "");
        });
        pas("7. Ce que l'étape rendra est relevé ; Dev redevient maire, sans métier d'ingénieur ni droits d'équipe",
                () -> {
                    E2eTelephone.fermer();
                    roleAvant = lire(rcon("e2emairie role " + nom())).get("id");
                    plafondAvant = Long.parseLong(fournisseur().get("plafondDemain"));
                    plafondNeuf = plafondAvant - 3L;
                    reponse = rcon("e2emairie inventaire noter " + nom());
                    ANNONCES.clear();
                    rcon("e2emairie frein");
                    rcon("role mayor set " + nom());
                    rcon("role set " + nom() + " citoyen");
                    rcon("deop " + nom());
                }, () -> annoncesAvec("Un nouveau maire", nom()) == 1 && !mc().player.hasPermissions(2)
                        && E2eTelephone.ecoule() >= 2.0, () -> "annonces " + ANNONCES, () -> {
                            exiger(plafondNeuf > 1L, "plafond trop bas pour etre abaisse : " + plafondAvant);
                            exiger("citoyen".equals(lire(rcon("e2emairie role " + nom())).get("id")), "metier");
                            lignesAvant = nombre(etat(), "lignes");
                            return "métier d'avant " + roleAvant + ", plafond " + plafondAvant + ", " + reponse
                                    .replace(" FIN_E2E", "");
                        });
        ouvrirBureau("7. Dev ouvre le bureau");
        trouver("7. Onglet Réseaux : « " + FOURNISSEUR + " » y est, fondé par " + PASSEUR, FOURNISSEUR);
        saisie("7. « Plafond du courant » : la saisie s'ouvre", () -> "cap.power");
        pas("7. Le plafond abaissé : la confirmation s'ouvre", () -> valider("value", Long.toString(plafondNeuf),
                "reason", MOTIF_RESEAU), E2eMairie::confirmationOuverte, () -> "ecran " + mc().screen, null);
        pas("7. La baisse est confirmée : au lendemain", E2eMairie::confirmer,
                () -> Long.toString(plafondNeuf).equals(fournisseur().get("plafondDemain")) && ecran() != null
                        && E2eTelephone.ecoule() >= 1.0, () -> fournisseur().toString(),
                () -> "plafond " + plafondAvant + " -> " + plafondNeuf + " demain");
        trouver("7. La ligne de « " + FOURNISSEUR + " »", FOURNISSEUR);
        saisie("7. « Prix » de « " + FOURNISSEUR + " » : la saisie s'ouvre", () -> "price." + rang(FOURNISSEUR));
        pas("7. Le maire fixe le prix de « " + FOURNISSEUR + " » au bureau, avec son motif", () -> valider("value",
                Long.toString(plafondNeuf - 1L), "reason", MOTIF_RESEAU),
                () -> Long.toString(plafondNeuf - 1L).equals(fournisseur().get("prixDemain")) && ecran() != null
                        && E2eTelephone.ecoule() >= 1.0, () -> fournisseur().toString(),
                () -> "prix de demain " + (plafondNeuf - 1L));
        pas("7. Dev devant l'antenne de « " + OPERATEUR + " »", () -> {
            E2eTelephone.fermer();
            E2eTelephone.placerJoueur(antenneDuPasseur().south(2), 180, 30);
        }, () -> E2eTelephone.ecoule() >= 2.0 && E2eTelephone.pres(antenneDuPasseur().south(2)),
                () -> "joueur en " + mc().player.blockPosition(), null);
        pas("7. Clic droit, main vide : le panneau de l'antenne d'un autre s'ouvre au maire", () -> {
            mainVide();
            Vec3 point = Vec3.atCenterOf(antenneDuPasseur()).add(0, 0, 0.5);
            mc().gameMode.useItemOn(mc().player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(point, Direction.SOUTH, antenneDuPasseur(), false));
        }, () -> antenne() != null && E2eTelephone.ecoule() >= 1.0, () -> "ecran " + mc().screen, null);
        pas("7. Onglet du tarif : un champ « Motif » et le montant",
                () -> clicEn(antenne().centreOf(
                        dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Tab.TARIFF, null, "")),
                () -> antenne() != null && antenne().tab()
                        == dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Tab.TARIFF && champs().size() == 2
                        && E2eTelephone.ecoule() >= 0.8, () -> "ecran " + mc().screen, null);
        pas("7. Motif puis montant tapés", () -> {
            var motif = champs().get(0);
            clicEn(new double[] {motif.getX() + motif.getWidth() / 2.0, motif.getY() + 4});
            taper(MOTIF_RESEAU);
            clicEn(antenne().centreOf(null, null, ""));
            taper("7");
        }, () -> E2eTelephone.ecoule() >= 1.0, () -> "ecran " + mc().screen, null);
        pas("7. « Fixer » : le forfait de « " + OPERATEUR + " » est réglé pour demain, au panneau, avec le motif",
                () -> clicEn(antenne().centreOf(null,
                        dev.oneforallsurvival.phone.net.OperatorActionPacket.Action.SET_TARIFF, "")),
                () -> "7".equals(operateur().get("tarifDemain")) && E2eTelephone.ecoule() >= 1.0,
                () -> operateur().toString(), () -> "forfait de demain 7");
        pas("7. Une pioche en main, devant l'antenne", () -> {
            E2eTelephone.fermer();
            rcon("item replace entity " + nom() + " hotbar.8 with minecraft:diamond_pickaxe");
            mc().player.getInventory().selected = 8;
        }, () -> E2eTelephone.ecoule() >= 1.5 && mc().player.getMainHandItem().is(Items.DIAMOND_PICKAXE),
                () -> "main " + mc().player.getMainHandItem(), null);
        long[] tic = {-1L};
        pas("7. Accroupi, clic gauche tenu : le maire démonte l'antenne d'un autre", () -> {
            // Sous un écran vide : sans souris prise, le jeu annule à chaque tic un minage tenu.
            mc().setScreen(new net.minecraft.client.gui.screens.Screen(Component.empty()) {});
            mc().options.keyShift.setDown(true);
            tic[0] = -1L;
        }, () -> {
            if (mc().level.getBlockState(antenneDuPasseur()).is(PhoneRegistry.ANTENNA.get())) {
                long t = mc().level.getGameTime();
                if (t != tic[0]) {
                    if (tic[0] < 0L) {
                        mc().gameMode.startDestroyBlock(antenneDuPasseur(), Direction.SOUTH);
                    } else {
                        mc().gameMode.continueDestroyBlock(antenneDuPasseur(), Direction.SOUTH);
                    }
                    mc().player.swing(InteractionHand.MAIN_HAND);
                    tic[0] = t;
                }
                return false;
            }
            return E2eTelephone.ecoule() >= 3.0;
        }, () -> "bloc " + mc().level.getBlockState(antenneDuPasseur()) + " ; " + diagnosticMinage(),
                () -> "antenne démontée en " + String.format("%.1f", E2eTelephone.ecoule()) + " s (délai du pas 25 s) ; "
                        + diagnosticMinage());
        pas("7. L'antenne est démontée", () -> {
            mc().options.keyShift.setDown(false);
            mc().setScreen(null);
        }, () -> E2eTelephone.ecoule() >= 1.5 && !mc().level.getBlockState(antenneDuPasseur()).is(PhoneRegistry.ANTENNA.get()),
                () -> "bloc " + mc().level.getBlockState(antenneDuPasseur()), null);
        ouvrirBureau("7. Dev rouvre le bureau");
        supprimer(FOURNISSEUR, () -> "false".equals(fournisseur().get("existe")));
        supprimer(OPERATEUR, () -> "false".equals(operateur().get("existe")));
        pas("7. Registre : une ligne par geste, ni plus ni moins", E2eTelephone::fermer,
                () -> E2eTelephone.ecoule() >= 1.5, () -> "", () -> {
                    long ajoutees = nombre(etat(), "lignes") - lignesAvant;
                    List<String> neuves = registreServeur().subList(0, (int) ajoutees);
                    // Plafond, prix au bureau, forfait au panneau, antenne démontée, deux suppressions.
                    exiger(ajoutees == 6, ajoutees + " ligne(s) ajoutee(s) : " + neuves);
                    exiger(neuves.stream().filter(l -> l.contains(MOTIF_RESEAU)).count() == 5
                            && neuves.stream().allMatch(l -> l.contains(nom())), "motifs ou auteur : " + neuves);
                    return String.join(" / ", neuves);
                });
        pas("7. Passeur revient : il lit ses avis, un par geste qui le touche", () -> reponse = rcon(
                "e2emairie entrer " + PASSEUR + " " + E2eTelephone.xyz(m.offset(-2, 0, 2))),
                () -> E2eTelephone.ecoule() >= 2.0, () -> reponse, () -> {
                    List<String> avis = liste(lire(reponse).get("avis"));
                    for (String attendu : new String[] {"power.cap_lowered", "power.tariff_by_mayor",
                            "operator.tariff_by_mayor", "townhall.field.break_antenna", "power.supplier_removed_founder",
                            "operator.removed_founder"}) {
                        exiger(avis.stream().filter(attendu::equals).count() == 1, attendu + " ; avis " + avis);
                    }
                    passeurPorte = nombre(bureauDe(PASSEUR), "porte");
                    rcon("e2emairie quitter " + PASSEUR);
                    return "avis " + avis + " ; il porte " + passeurPorte;
                });
        pas("7. Rendus : opérateur, plafond, métier, grade du maire, inventaire ; le poste vide est retiré", () -> {
            rcon("op " + nom());
            rcon("power cap " + plafondAvant + " remise de l'essai");
            rcon("role set " + nom() + " " + roleAvant);
            rcon("setblock " + E2eTelephone.xyz(posteDuPasseur()) + " minecraft:air");
            rcon("kill @e[type=minecraft:item,x=" + m.getX() + ",y=" + m.getY() + ",z=" + m.getZ() + ",distance=..24]");
            reponse = rcon("e2emairie inventaire rendre " + nom());
            ANNONCES.clear();
            rcon("e2emairie frein");
            rcon("role mayor set " + MAIRE);
        }, () -> annoncesAvec("Un nouveau maire", MAIRE) == 1 && mc().player.hasPermissions(2)
                && E2eTelephone.ecoule() >= 2.0, () -> "annonces " + ANNONCES + " ; " + reponse, () -> {
                    exiger("0".equals(lire(reponse).get("ecarts")), reponse);
                    exiger(roleAvant.equals(lire(rcon("e2emairie role " + nom())).get("id")), "metier non rendu");
                    exiger(Long.toString(plafondAvant).equals(fournisseur().get("plafondDemain")),
                            "plafond non rendu : " + fournisseur());
                    exiger("false".equals(fournisseur().get("existe")) && "false".equals(operateur().get("existe")),
                            "il reste un reseau : " + fournisseur() + " " + operateur());
                    return "métier " + roleAvant + ", plafond " + plafondAvant + ", " + reponse.replace(" FIN_E2E", "")
                            + ", aucun réseau de l'étape ne reste";
                });
    }

    /** Étape seule : un minuit, l'impôt de Dev (présent) et celui d'Absent à sa connexion. */
    private static void minuit() {
        pas("3. Absent revient et reçoit le versement, puis 2000 cuivres ; Dev en reçoit 5000", () -> {
            rcon("e2emairie entrer " + ABSENT + " " + E2eTelephone.xyz(m.offset(2, 0, 2)));
            rcon("eco give " + ABSENT + " 2000 essai de la mairie");
            rcon("eco give " + nom() + " 5000 essai de la mairie");
        }, () -> E2eTelephone.ecoule() >= 2.0 && nombre(bureauDe(ABSENT), "porte") >= VERSEMENT + 2000L
                && nombre(bureauDe(ABSENT), "attente") == 0L && valeur() >= 5000L,
                () -> "Absent " + bureauDe(ABSENT) + ", Dev " + valeur(), () -> {
                    absentAvant = nombre(bureauDe(ABSENT), "porte");
                    return "Absent porte " + absentAvant + ", Dev " + valeur();
                });
        pas("3. Absent se déconnecte ; minuit (horloge de l'essai) : taxe 5 % et impôt 2 % en vigueur, Dev imposé et prévenu",
                () -> {
                    rcon("e2emairie quitter " + ABSENT);
                    porteAvantMinuit = valeur();
                    tresorAvant = nombre(etat(), "tresor");
                    IMPOTS.clear();
                    reponse = rcon("e2etresor horloge frontiere 3");
                }, () -> E2eTelephone.ecoule() >= 5.0 && "5".equals(etat().get("taxe")) && IMPOTS.size() == 1,
                () -> reponse + " ; " + etat() + " ; avis " + IMPOTS, () -> {
                    long du = (porteAvantMinuit - SEUIL) * 2L / 100L;
                    exiger(IMPOTS.get(0).contains(CoinMath.format(du).getString()), "avis " + IMPOTS.get(0) + ", du " + du);
                    // Un salaire de quelques cuivres peut tomber au même minuit : la marge reste très sous l'impôt.
                    long ecart = valeur() - (porteAvantMinuit - du);
                    exiger(ecart >= 0L && ecart <= du / 4L, "Dev " + porteAvantMinuit + " -> " + valeur() + ", du " + du);
                    exiger("2".equals(bureauDe(nom()).get("impot")), bureauDe(nom()).toString());
                    return IMPOTS.get(0) + " ; Dev " + porteAvantMinuit + " -> " + valeur() + ", trésor " + tresorAvant
                            + " -> " + etat().get("tresor");
                });
        pas("3. Absent se connecte : imposé sur ses pièces portées", () -> {
            tresorAvant = nombre(etat(), "tresor");
            reponse = rcon("e2emairie entrer " + ABSENT + " " + E2eTelephone.xyz(m.offset(2, 0, 2)));
        }, () -> E2eTelephone.ecoule() >= 2.0, () -> reponse, () -> {
            absentPorte = nombre(bureauDe(ABSENT), "porte");
            long attendu = absentAvant - (absentAvant - SEUIL) * 2L / 100L;
            exiger(absentPorte == attendu, "Absent porte " + absentPorte + " au lieu de " + attendu);
            rcon("e2emairie quitter " + ABSENT);
            return "Absent " + absentAvant + " -> " + absentPorte + ", trésor " + tresorAvant + " -> "
                    + etat().get("tresor");
        });
    }

    private static int compte(String reponseEntree, String titre) {
        String liste = lire(reponseEntree).getOrDefault("annonces", "[]");
        int n = 0;
        for (String t : liste.substring(1, liste.length() - 1).split(";")) {
            if (t.equals(titre.replace(' ', '_'))) {
                n++;
            }
        }
        return n;
    }

    /** Dev, à l'antenne « Mairie » de l'étape du téléphone, ouvre Écho et lit les annonces de la mairie dans la page. */
    private static void echoDansLaPage() {
        pas("Écho : Dev, à l'antenne Mairie, reçoit un téléphone avec sa carte (aucune carte nouvelle)", () -> {
            E2eTelephone.fermer();
            E2eTelephone.placerJoueur(E2eTelephone.alleeA(), 90, 20);
            reponse = rcon("e2emairie telephone " + nom());
        }, () -> E2eTelephone.ecoule() >= 3.0 && E2eTelephone.pres(E2eTelephone.alleeA())
                && lire(reponse).containsKey("case")
                && mc().player.getInventory().getItem(Integer.parseInt(lire(reponse).get("case"))).is(PhoneRegistry.PHONE.get()),
                () -> reponse, () -> reponse.replace(" FIN_E2E", ""));
        // La case tenue part au serveur au tick suivant : la carte ne se glisse qu'après.
        pas("Écho : Dev prend le téléphone en main",
                () -> mc().player.getInventory().selected = Integer.parseInt(lire(reponse).get("case")),
                () -> E2eTelephone.ecoule() >= 1.0 && mc().player.getMainHandItem().is(PhoneRegistry.PHONE.get()),
                () -> "main " + mc().player.getMainHandItem(), null);
        // Un téléphone neuf demande d'abord son code : une carte ne se glisse que dans un téléphone déverrouillé.
        E2eTelephone.pasD(30, "Écho : le téléphone neuf de Dev s'ouvre, son code choisi",
                () -> reponse = rcon("e2etel photo devouvrir " + nom()),
                () -> E2eTelephone.ecoule() >= 1.5 && "UNLOCKED".equals(lire(reponse).get("verrou")), () -> reponse, null);
        pas("Écho : Dev glisse la carte dans le téléphone", () -> reponse = rcon("e2etel store devcarte " + nom()),
                () -> E2eTelephone.ecoule() >= 1.0 && "ACTIVE".equals(lire(reponse).get("validite")), () -> reponse, null);
        E2eTelephone.pasD(15, "Écho : Dev ferme l'inventaire", E2eTelephone::fermer, () -> E2eTelephone.ecoule() >= 0.8,
                () -> "écran " + mc().screen, null);
        E2eTelephone.pasD(30, "Écho : le téléphone de Dev s'ouvre, avec du réseau",
                () -> reponse = rcon("e2etel photo devouvrir " + nom()),
                () -> E2eTelephone.ecoule() >= 1.5 && E2eEcosysteme.telephoneOuvert()
                        && (E2eEcosysteme.web() == null || E2eEcosysteme.web().pageReady()),
                () -> reponse + " ; écran " + mc().screen, () -> {
                    exiger(E2eEcosysteme.web() != null, "client sans MCEF : la page d'Echo ne peut pas etre lue");
                    return "page ouverte";
                });
        E2eEcosysteme.toucher("Écho : Dev touche l'icône d'Écho", "app-echo", "ec-new");
        E2eEcosysteme.dansLaPage("Écho : la page montre les annonces de la mairie, comptes vérifiés",
                "(function(){var a=Array.prototype.slice.call(document.querySelectorAll('#ec-list .ec-post'))"
                        + ".filter(function(p){return !!p.querySelector('.ec-check');});return{t:a.map(function(p){"
                        + "return p.querySelector('.ec-text').textContent;}).join(' || ')};})()",
                x -> {
                    String t = x.get("t").getAsString();
                    return t.contains(TAXE_TITRE + " — ") && t.contains(TITRE + " — " + TEXTE) && t.contains("Un nouveau maire — ")
                            && t.contains("Fin de mandat du maire — ");
                }, "mairie_echo");
        appliMairieDansLaPage();
        pas("Écho : Dev ferme le téléphone ; le téléphone et la carte de l'étape lui sont retirés", () -> {
            E2eTelephone.fermer();
            rcon("clear " + nom() + " oneforallsurvival:phone");
            rcon("clear " + nom() + " oneforallsurvival:sim_card");
        }, () -> E2eTelephone.ecoule() >= 1.0, () -> "", null);
    }

    /**
     * Lot Maire M4 : le même téléphone. L'équipe nomme Dev maire, l'appli Mairie paraît à son accueil avec ses cinq
     * onglets, il y relit l'annonce de la fête ; le grade rendu à Maire, le joueur simulé, elle se ferme et disparaît.
     */
    private static void appliMairieDansLaPage() {
        E2eEcosysteme.toucher("Appli Mairie : Dev ferme Écho", "ec-close", "app-echo");
        pas("Appli Mairie : l'équipe nomme Dev maire : l'appli paraît à son accueil",
                () -> {
                    // Comme au début de l'étape : Dev ne doit gagner aucun salaire de maire, sa dette fausserait le
                    // rattrapage que la relance du trésor relit (le temps du jour est déjà noté à ce moment-là).
                    rcon("eco salary set mayor 0");
                    reponse = rcon("role mayor set " + nom());
                },
                () -> E2eTelephone.ecoule() >= 1.5 && E2eEcosysteme.web() != null
                        && E2eEcosysteme.web().rects().containsKey("app-town"),
                () -> reponse + " ; mise en page " + E2eEcosysteme.web().rects().keySet(), null);
        E2eEcosysteme.toucher("Appli Mairie : Dev touche son icône", "app-town", "tw-tab-announcements");
        E2eEcosysteme.dansLaPage("Appli Mairie : le maire voit les cinq onglets et peut agir",
                "{n:document.querySelectorAll('#tw-tabs [id^=tw-tab-]').length,t:document.getElementById('tw-head')"
                        + ".textContent}",
                x -> x.get("n").getAsInt() == 5 && !x.get("t").getAsString().contains("Lecture seule"), "mairie_appli");
        E2eEcosysteme.toucher("Appli Mairie : Dev ouvre l'onglet des annonces", "tw-tab-announcements",
                "tw-tab-announcements"); // « Nouvelle annonce » est sous la liste, longue ici : hors de l'écran
        E2eEcosysteme.dansLaPage("Appli Mairie : l'annonce de la fête est relue au téléphone",
                "{t:document.getElementById('tw-list').textContent}",
                x -> x.get("t").getAsString().contains(TEXTE), "mairie_appli_annonces");
        pas("Appli Mairie : le grade retourne à " + MAIRE + " : l'appli de Dev se ferme et quitte l'accueil",
                () -> {
                    reponse = rcon("role mayor set " + MAIRE);
                    rcon("eco salary set mayor " + salaireAvant);
                },
                () -> E2eTelephone.ecoule() >= 1.5 && E2eEcosysteme.web() != null
                        && E2eEcosysteme.web().rects().containsKey("app-echo")
                        && !E2eEcosysteme.web().rects().containsKey("app-town"),
                () -> reponse + " ; mise en page " + E2eEcosysteme.web().rects().keySet(), null);
    }

    /** Étape seule : ce que la relance relit, et son horloge. */
    private static void noter(boolean seule) {
        pas("Mairie : état d'avant l'arrêt écrit", () -> {
            Map<String, String> e = etat();
            long relance = Long.parseLong(lire(rcon("e2etresor horloge")).get("minutes")) + DEUX_JOURS_MIN;
            List<String> lignes = new ArrayList<>();
            lignes.add("origine=" + E2eTelephone.xyz(m));
            lignes.add("depart=" + E2eTelephone.xyz(depart));
            lignes.add("relance=" + relance);
            lignes.add("registre=" + String.join(" || ", registreServeur()));
            lignes.add("annonces=" + e.get("annonces"));
            lignes.add("passeur=" + passeurPorte);
            if (seule) {
                lignes.add("amende=" + amendeFixee);
                lignes.add("absent=" + absentPorte);
            }
            try {
                Files.write(fichier(), lignes, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
        }, () -> E2eTelephone.ecoule() >= 1.0, () -> "", () -> "écrit dans " + FICHIER + " ; -Pe2eHorloge="
                + lireFichier().get("relance"));
    }

    /** Passage complet : les références des relances d'avant, que l'étape a changées, puis les siennes. */
    private static void reecrire() {
        pas("Mairie : références de relance réécrites (monnaie, commerce, trésor)", () -> {
            Minecraft minecraft = mc();
            String stats = rcon("eco stats").trim().replace('\n', '|');
            String ledger = rcon("eco ledger").split("\n")[0].trim();
            long coffre = E2eTresor.renoterAvantArret(minecraft);
            E2eCommerce.noterStatsAvantArret(minecraft, stats);
            E2eMonnaie.noterCoffreAvantArret(minecraft, coffre, stats, ledger);
            reponse = stats;
        }, () -> E2eTelephone.ecoule() >= 1.0, () -> "", () -> {
            exiger("0".equals(etat().get("tresor")), "le tresor n'est pas vide : " + etat());
            return "références réécrites : " + reponse;
        });
        noter(false);
    }

    // ================================================================================================
    // Relance
    // ================================================================================================

    static void relancePhase() {
        pas("Relance (mairie) : état d'avant l'arrêt relu : registre entier, taxe de 5 % en vigueur", () -> {
            E2eTelephone.fermer();
        }, () -> E2eTelephone.ecoule() >= 1.0, () -> "", () -> {
            Map<String, String> lu = lireFichier();
            m = position(lu.get("origine"));
            depart = mc().player.blockPosition();
            List<String> registre = registreServeur();
            String[] avant = lu.get("registre").split(" \\|\\| ");
            for (String ligne : avant) {
                exiger(registre.contains(ligne), "ligne perdue : " + ligne + " ; registre " + registre);
            }
            Map<String, String> e = etat();
            exiger("5".equals(e.get("taxe")), "taxe " + e);
            for (String titre : new String[] {TITRE, TAXE_TITRE}) {
                exiger(e.get("annonces").contains(titre.replace(' ', '_')), "annonce perdue : " + titre + " ; " + e);
            }
            String barreme = "";
            if (lu.containsKey("amende")) {
                Map<String, String> b = bureauDe(nom());
                exiger("2".equals(b.get("impot")) && lu.get("amende").equals(b.get("amende")), "impot ou bareme " + b);
                barreme = " ; impôt 2 % et amende " + b.get("amende") + " relus";
            }
            return avant.length + " ligne(s) du registre relues à l'identique (numéros et motifs) sur " + registre.size()
                    + " ; taxe en vigueur 5 %" + barreme;
        });
        pas("Relance (mairie) : la marque d'impôt est relue : les deux jours nouveaux sont prélevés, pas celui déjà réglé",
                () -> {}, () -> E2eTelephone.ecoule() >= 2.0, () -> "", () -> {
                    if (!lireFichier().containsKey("absent")) {
                        exiger(IMPOTS.isEmpty(), "impot sans taux : " + IMPOTS);
                        return "passage complet : impôt à 0, aucun avis";
                    }
                    exiger(IMPOTS.size() == 2, "avis d'impot a la connexion : " + IMPOTS);
                    return "avis reçus à la connexion : " + String.join(" / ", IMPOTS);
                });
        pas("Relance (mairie) : Absent revient : ses pièces ne sont prélevées que des deux jours nouveaux", () -> {
            if (lireFichier().containsKey("absent")) {
                reponse = rcon("e2emairie entrer " + ABSENT + " " + E2eTelephone.xyz(m.offset(2, 0, 2)));
            }
        }, () -> E2eTelephone.ecoule() >= 2.0, () -> reponse, () -> {
            String lu = lireFichier().get("absent");
            if (lu == null) {
                return "passage complet : pas d'Absent imposé";
            }
            long attendu = Long.parseLong(lu);
            for (int jour = 0; jour < 2; jour++) {
                attendu -= (attendu - SEUIL) * 2L / 100L;
            }
            long porte = nombre(bureauDe(ABSENT), "porte");
            exiger(porte == attendu, "Absent porte " + porte + " au lieu de " + attendu);
            rcon("e2emairie quitter " + ABSENT);
            return "Absent " + lu + " -> " + porte;
        });
        preparer("Relance : ");
        pas("Relance (mairie) : Tard, qui n'a jamais rien lu, se connecte : les annonces de plus de 24 h ne sont pas redites",
                () -> {
                    rcon("gamemode survival " + nom());
                    E2eTelephone.placerJoueur(m.offset(0, 0, 5), 180, 10);
                    reponse = rcon("e2emairie entrer " + TARD + " " + E2eTelephone.xyz(m.offset(2, 0, 2)));
                }, () -> E2eTelephone.ecoule() >= 2.0 && E2eTelephone.pres(m.offset(0, 0, 5)), () -> reponse, () -> {
                    exiger(reponse.contains("nom=" + TARD) && compte(reponse, TITRE) == 0 && compte(reponse, TAXE_TITRE) == 0,
                            reponse);
                    return reponse.replace(" FIN_E2E", "");
                });
        pas("Relance (mairie) : les réseaux supprimés le restent ; Passeur revient, rien ne lui est refacturé ni redit",
                () -> reponse = rcon("e2emairie entrer " + PASSEUR + " " + E2eTelephone.xyz(m.offset(-2, 0, 2))),
                () -> E2eTelephone.ecoule() >= 2.0, () -> reponse, () -> {
                    exiger("false".equals(fournisseur().get("existe")) && "false".equals(operateur().get("existe")),
                            "reseau revenu : " + fournisseur() + " " + operateur());
                    List<String> avis = liste(lire(reponse).get("avis"));
                    exiger(avis.stream().noneMatch(a -> a.startsWith("power.") || a.startsWith("operator.")
                            || a.startsWith("townhall.field.")), "avis redits : " + avis);
                    long porte = nombre(bureauDe(PASSEUR), "porte");
                    long attendu = Long.parseLong(lireFichier().get("passeur"));
                    exiger(porte == attendu, "Passeur porte " + porte + " au lieu de " + attendu);
                    rcon("e2emairie quitter " + PASSEUR);
                    return "ni « " + FOURNISSEUR + " » ni « " + OPERATEUR + " », aucun avis, il porte toujours " + porte;
                });
        acheter("Relance (mairie) : ", 5L);
        finir("Relance : ");
    }

    private static BlockPos position(String xyz) {
        String[] t = xyz.split(" ");
        return new BlockPos(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
    }
}
